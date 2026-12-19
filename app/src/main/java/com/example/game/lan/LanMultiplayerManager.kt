package com.example.game.lan

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.example.game.model.GameMode
import com.example.game.model.Team
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

data class DiscoveredHost(
    val id: String,
    val roomName: String,
    val hostIp: String,
    val port: Int,
    val mode: GameMode,
    val playerCount: Int,
)

data class LanPeer(
    val id: String,
    val callsign: String,
    val team: Team,
    val isHost: Boolean,
    val ready: Boolean = true,
)

data class LanSessionState(
    val isHosting: Boolean = false,
    val isConnected: Boolean = false,
    val isDiscovering: Boolean = false,
    val localIp: String = "0.0.0.0",
    val port: Int = LanMultiplayerManager.TCP_PORT,
    val selectedMode: GameMode = GameMode.STORY_LAN,
    val localTeam: Team = Team.ALPHA,
    val peers: List<LanPeer> = emptyList(),
    val discoveredHosts: List<DiscoveredHost> = emptyList(),
    val statusMessage: String = "Ready on local Wi-Fi or hotspot",
    val errorMessage: String? = null,
)

data class RemotePacket(
    val type: String,
    val senderId: String,
    val payload: JSONObject,
)

/**
 * Offline local Wi-Fi / Hotspot LAN multiplayer manager using Android NSD (DNS-SD)
 * plus direct TCP control channel (events/lobby) and UDP 20Hz snapshot channel.
 */
class LanMultiplayerManager(private val context: Context) {

    companion object {
        const val SERVICE_TYPE = "_deadsector._tcp."
        const val TCP_PORT = 19879
        const val UDP_PORT = 19880
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null

    private val _state = MutableStateFlow(LanSessionState(localIp = getLocalIpv4()))
    val state: StateFlow<LanSessionState> = _state.asStateFlow()

    var onGameStartReceived: ((GameMode) -> Unit)? = null
    var onRemoteEventReceived: ((RemotePacket) -> Unit)? = null

    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    private var clientWriter: PrintWriter? = null
    private val clientWriters = ConcurrentHashMap<String, PrintWriter>()
    private val clientAddresses = ConcurrentHashMap<String, InetAddress>()
    private var udpSocket: DatagramSocket? = null

    private var hostJob: Job? = null
    private var clientJob: Job? = null
    private var udpJob: Job? = null

    private var registeredServiceName: String? = null
    private var discoveryActive = false

    private val registrationListener = object : NsdManager.RegistrationListener {
        override fun onRegistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
            _state.update { it.copy(statusMessage = "Hosting on ${it.localIp}:$TCP_PORT (share IP directly)") }
        }
        override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit
        override fun onServiceRegistered(serviceInfo: NsdServiceInfo?) {
            registeredServiceName = serviceInfo?.serviceName
            _state.update { it.copy(statusMessage = "Room broadcast live on Wi-Fi (${it.localIp})") }
        }
        override fun onServiceUnregistered(serviceInfo: NsdServiceInfo?) = Unit
    }

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(regType: String?) {
            discoveryActive = true
            _state.update { it.copy(isDiscovering = true, statusMessage = "Scanning local Wi-Fi for bunkers…") }
        }
        override fun onServiceFound(service: NsdServiceInfo?) {
            val s = service ?: return
            if (s.serviceType.contains("deadsector")) {
                runCatching {
                    nsdManager?.resolveService(s, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit
                        override fun onServiceResolved(info: NsdServiceInfo?) {
                            val resolved = info ?: return
                            val ip = resolved.host?.hostAddress ?: return
                            if (ip == _state.value.localIp && _state.value.isHosting) return
                            val discovered = DiscoveredHost(
                                id = "${ip}:${resolved.port}",
                                roomName = resolved.serviceName.ifBlank { "Bunker Room" },
                                hostIp = ip,
                                port = resolved.port,
                                mode = GameMode.STORY_LAN,
                                playerCount = 1,
                            )
                            _state.update { st ->
                                val filtered = st.discoveredHosts.filterNot { it.id == discovered.id } + discovered
                                st.copy(discoveredHosts = filtered, statusMessage = "Found ${filtered.size} room(s)")
                            }
                        }
                    })
                }
            }
        }
        override fun onServiceLost(service: NsdServiceInfo?) {
            val name = service?.serviceName ?: return
            _state.update { st ->
                st.copy(discoveredHosts = st.discoveredHosts.filterNot { it.roomName == name })
            }
        }
        override fun onDiscoveryStopped(serviceType: String?) {
            discoveryActive = false
            _state.update { it.copy(isDiscovering = false) }
        }
        override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
            discoveryActive = false
            _state.update { it.copy(isDiscovering = false, statusMessage = "Auto-scan unavailable — join by IP") }
        }
        override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
    }

    fun refreshLocalIp() {
        _state.update { it.copy(localIp = getLocalIpv4()) }
    }

    fun setSelectedMode(mode: GameMode) {
        _state.update { it.copy(selectedMode = mode) }
    }

    fun toggleLocalTeam(callsign: String) {
        val nextTeam = if (_state.value.localTeam == Team.ALPHA) Team.BRAVO else Team.ALPHA
        _state.update { st ->
            st.copy(
                localTeam = nextTeam,
                peers = st.peers.map { if (it.callsign == callsign) it.copy(team = nextTeam) else it },
            )
        }
        sendReliableEvent(
            "TEAM_SWAP",
            JSONObject().put("callsign", callsign).put("team", nextTeam.name),
        )
    }

    fun startDiscovery() {
        refreshLocalIp()
        if (discoveryActive) return
        runCatching {
            multicastLock = wifiManager?.createMulticastLock("deadsector_nsd")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            nsdManager?.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }.onFailure {
            _state.update { it.copy(statusMessage = "Enter Host IP to connect directly on hotspot") }
        }
    }

    fun stopDiscovery() {
        if (discoveryActive) {
            runCatching { nsdManager?.stopServiceDiscovery(discoveryListener) }
            discoveryActive = false
        }
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        _state.update { it.copy(isDiscovering = false) }
    }

    fun hostRoom(callsign: String, mode: GameMode) {
        leaveSession()
        val ip = getLocalIpv4()
        val hostPeer = LanPeer(id = "host", callsign = callsign, team = Team.ALPHA, isHost = true, ready = true)
        _state.update {
            it.copy(
                isHosting = true,
                isConnected = true,
                localIp = ip,
                selectedMode = mode,
                localTeam = Team.ALPHA,
                peers = listOf(hostPeer),
                errorMessage = null,
                statusMessage = "Opening bunker on $ip:$TCP_PORT…",
            )
        }

        // Start TCP Server
        hostJob = scope.launch {
            runCatching {
                val ss = ServerSocket(TCP_PORT)
                serverSocket = ss
                registerNsdService("DS19-$callsign")
                startUdpListener()
                while (!ss.isClosed) {
                    val sock = ss.accept()
                    val peerId = "peer_${sock.inetAddress.hostAddress}_${System.currentTimeMillis() % 10000}"
                    clientAddresses[peerId] = sock.inetAddress
                    val writer = PrintWriter(sock.getOutputStream(), true)
                    clientWriters[peerId] = writer
                    launch { handleHostClient(peerId, sock) }
                }
            }.onFailure { err ->
                if (_state.value.isHosting) {
                    _state.update { it.copy(errorMessage = "Host error: ${err.message}", isHosting = false, isConnected = false) }
                }
            }
        }
    }

    private fun handleHostClient(peerId: String, sock: Socket) {
        try {
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            while (!sock.isClosed) {
                val line = reader.readLine() ?: break
                val json = runCatching { JSONObject(line) }.getOrNull() ?: continue
                val type = json.optString("type")
                when (type) {
                    "JOIN" -> {
                        val callsign = json.optString("callsign", "ALLY")
                        val team = if (_state.value.selectedMode == GameMode.GRIEF_LAN) {
                            if (_state.value.peers.size % 2 == 1) Team.BRAVO else Team.ALPHA
                        } else Team.ALPHA
                        val newPeer = LanPeer(peerId, callsign, team, isHost = false)
                        _state.update { st -> st.copy(peers = st.peers.filterNot { it.id == peerId } + newPeer) }
                        broadcastLobbyPeers()
                    }
                    "TEAM_SWAP" -> {
                        val teamStr = json.optString("team", "ALPHA")
                        val t = runCatching { Team.valueOf(teamStr) }.getOrDefault(Team.ALPHA)
                        _state.update { st ->
                            st.copy(peers = st.peers.map { if (it.id == peerId) it.copy(team = t) else it })
                        }
                        broadcastLobbyPeers()
                    }
                    else -> {
                        onRemoteEventReceived?.invoke(RemotePacket(type, peerId, json))
                        // Relay to all other clients
                        clientWriters.forEach { (id, w) ->
                            if (id != peerId) runCatching { w.println(line) }
                        }
                    }
                }
            }
        } finally {
            clientWriters.remove(peerId)
            clientAddresses.remove(peerId)
            _state.update { st -> st.copy(peers = st.peers.filterNot { it.id == peerId }) }
            broadcastLobbyPeers()
            runCatching { sock.close() }
        }
    }

    private fun broadcastLobbyPeers() {
        val st = _state.value
        val arr = org.json.JSONArray()
        st.peers.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("callsign", p.callsign)
                    .put("team", p.team.name)
                    .put("isHost", p.isHost)
            )
        }
        val msg = JSONObject()
            .put("type", "LOBBY_SYNC")
            .put("mode", st.selectedMode.name)
            .put("peers", arr)
            .toString()
        clientWriters.values.forEach { w -> runCatching { w.println(msg) } }
    }

    fun joinRoom(hostIp: String, port: Int, callsign: String) {
        leaveSession()
        val trimmedIp = hostIp.trim()
        if (trimmedIp.isEmpty()) {
            _state.update { it.copy(errorMessage = "Enter a valid local IP address") }
            return
        }
        _state.update {
            it.copy(statusMessage = "Connecting to $trimmedIp:$port…", errorMessage = null)
        }
        clientJob = scope.launch {
            runCatching {
                val sock = Socket(trimmedIp, port)
                clientSocket = sock
                val writer = PrintWriter(sock.getOutputStream(), true)
                clientWriter = writer
                clientAddresses["host"] = sock.inetAddress
                writer.println(JSONObject().put("type", "JOIN").put("callsign", callsign).toString())
                _state.update {
                    it.copy(
                        isConnected = true,
                        isHosting = false,
                        statusMessage = "Connected to host $trimmedIp",
                    )
                }
                startUdpListener()
                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                while (!sock.isClosed) {
                    val line = reader.readLine() ?: break
                    val json = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    val type = json.optString("type")
                    when (type) {
                        "LOBBY_SYNC" -> {
                            val mode = runCatching { GameMode.valueOf(json.optString("mode")) }.getOrDefault(GameMode.STORY_LAN)
                            val arr = json.optJSONArray("peers")
                            val peers = mutableListOf<LanPeer>()
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val po = arr.getJSONObject(i)
                                    peers.add(
                                        LanPeer(
                                            id = po.optString("id"),
                                            callsign = po.optString("callsign"),
                                            team = runCatching { Team.valueOf(po.optString("team")) }.getOrDefault(Team.ALPHA),
                                            isHost = po.optBoolean("isHost"),
                                        )
                                    )
                                }
                            }
                            _state.update { it.copy(selectedMode = mode, peers = peers) }
                        }
                        "START_MATCH" -> {
                            val mode = runCatching { GameMode.valueOf(json.optString("mode")) }.getOrDefault(GameMode.STORY_LAN)
                            onGameStartReceived?.invoke(mode)
                        }
                        else -> {
                            onRemoteEventReceived?.invoke(RemotePacket(type, json.optString("senderId", "host"), json))
                        }
                    }
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(isConnected = false, errorMessage = "Unable to connect: ${err.message ?: "Host unreachable"}")
                }
            }
        }
    }

    fun startLanMatch() {
        val mode = _state.value.selectedMode
        val msg = JSONObject().put("type", "START_MATCH").put("mode", mode.name).toString()
        scope.launch {
            clientWriters.values.forEach { runCatching { it.println(msg) } }
        }
        onGameStartReceived?.invoke(mode)
    }

    fun sendReliableEvent(type: String, payload: JSONObject) {
        if (!_state.value.isConnected) return
        payload.put("type", type)
        val raw = payload.toString()
        scope.launch {
            if (_state.value.isHosting) {
                clientWriters.values.forEach { runCatching { it.println(raw) } }
            } else {
                runCatching { clientWriter?.println(raw) }
            }
        }
    }

    fun broadcastUdpSnapshot(snapshotJson: String) {
        if (!_state.value.isConnected) return
        val bytes = snapshotJson.toByteArray(Charsets.UTF_8)
        val sock = udpSocket ?: return
        scope.launch {
            clientAddresses.values.forEach { addr ->
                runCatching {
                    sock.send(DatagramPacket(bytes, bytes.size, addr, UDP_PORT))
                }
            }
        }
    }

    private fun startUdpListener() {
        if (udpJob?.isActive == true) return
        udpJob = scope.launch {
            runCatching {
                val sock = DatagramSocket(UDP_PORT)
                udpSocket = sock
                val buf = ByteArray(2048)
                while (!sock.isClosed) {
                    val pkt = DatagramPacket(buf, buf.size)
                    sock.receive(pkt)
                    val text = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                    val json = runCatching { JSONObject(text) }.getOrNull() ?: continue
                    val type = json.optString("type", "SNAP")
                    onRemoteEventReceived?.invoke(RemotePacket(type, json.optString("id", "peer"), json))
                }
            }
        }
    }

    private fun registerNsdService(serviceName: String) {
        runCatching {
            val info = NsdServiceInfo().apply {
                this.serviceName = serviceName
                this.serviceType = SERVICE_TYPE
                this.port = TCP_PORT
            }
            nsdManager?.registerService(info, NsdManager.PROTOCOL_DNS_SD, registrationListener)
        }
    }

    fun leaveSession() {
        registeredServiceName?.let {
            runCatching { nsdManager?.unregisterService(registrationListener) }
            registeredServiceName = null
        }
        hostJob?.cancel()
        clientJob?.cancel()
        udpJob?.cancel()
        runCatching { serverSocket?.close() }
        runCatching { clientSocket?.close() }
        runCatching { udpSocket?.close() }
        clientWriters.values.forEach { runCatching { it.close() } }
        clientWriters.clear()
        clientAddresses.clear()
        clientWriter = null
        serverSocket = null
        clientSocket = null
        udpSocket = null
        _state.update {
            it.copy(
                isHosting = false,
                isConnected = false,
                peers = emptyList(),
                errorMessage = null,
                statusMessage = "Disconnected",
            )
        }
    }

    private fun getLocalIpv4(): String = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces()
        for (intf in interfaces) {
            if (!intf.isUp || intf.isLoopback) continue
            for (addr in intf.inetAddresses) {
                if (!addr.isLoopbackAddress && addr is Inet4Address) {
                    return@runCatching addr.hostAddress ?: "0.0.0.0"
                }
            }
        }
        "127.0.0.1"
    }.getOrDefault("127.0.0.1")

    fun release() {
        stopDiscovery()
        leaveSession()
        scope.cancel()
    }
}
