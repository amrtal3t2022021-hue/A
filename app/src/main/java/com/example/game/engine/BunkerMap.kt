package com.example.game.engine

import com.example.game.model.Interactable
import com.example.game.model.InteractableType
import com.example.game.model.PerkType
import com.example.game.model.WeaponId

/**
 * Tile legend for the 32x32 Cold War Research Bunker & Courtyard map:
 *  0 = Open Floor (Indoors, concrete)
 *  9 = Open Courtyard (Outdoors, cobblestone + moonlight sky)
 *  1 = Bunker Concrete Wall (cracked/weathered)
 *  2 = Steel Blast Door Wall (locked until bought or unlocked)
 *  3 = Cryo-Lab Hazard Tile Wall
 *  4 = Courtyard Fence / Perimeter Wall
 *  5 = Glowing Cryo Containment Tank
 *  6 = Power Generator Turbine Block
 *  7 = Security Terminal Wall / Console
 *  8 = Extraction Heavy Gate (unlocks after 3 terminals)
 * 10 = Barricaded Window (zombies break boards / player repairs)
 * 11 = Supply Crate / Cover Pillar
 */
object BunkerMap {
    const val WIDTH = 32
    const val HEIGHT = 32

    const val TILE_FLOOR_INDOOR = 0
    const val TILE_WALL_CONCRETE = 1
    const val TILE_DOOR_STEEL = 2
    const val TILE_WALL_LAB = 3
    const val TILE_WALL_FENCE = 4
    const val TILE_WALL_CRYO = 5
    const val TILE_WALL_GENERATOR = 6
    const val TILE_WALL_TERMINAL = 7
    const val TILE_GATE_EXTRACTION = 8
    const val TILE_FLOOR_COURTYARD = 9
    const val TILE_WINDOW_BARRICADE = 10
    const val TILE_CRATE = 11

    // 32 rows x 32 cols.
    // Legend chars:
    //  '#' concrete wall, 'F' fence, '.' outdoor courtyard, ' ' indoor floor
    //  'D' locked steel door, 'L' lab tile wall, 'C' cryo tank, 'G' generator block
    //  'T' terminal pillar, 'E' extraction gate, 'W' window barricade, 'X' crate
    private val RAW_LAYOUT = arrayOf(
        "FFFFFFFFFFFF####################",
        "F..........#    #     GG     ###",
        "F..XX......#    #            # #",
        "F..........#    D     GG     # #",
        "F..........#    #            # #",
        "F..E.......#    #     GG     # #",
        "F..........#    ####D#####D### #",
        "F..........#    #            # #",
        "F..........W    #  X      X  # #",
        "F...X..X...#    #            # #",
        "F..........#    #            # #",
        "F..........D    D            # #",
        "F..........D    D            # #",
        "F..........#    #     XX     # #",
        "F..X.......#    #            # #",
        "F..........W    #            # #",
        "F..........####D###D#####D######",
        "F..........#LLL #        #LLLLL#",
        "F..XX......#L   #  C  C  #L   L#",
        "F..........#L   D        DL T L#",
        "F..........#L   #  C  C  #L   L#",
        "F..........#L   #        #L   L#",
        "F..........#L   ###D######L   L#",
        "FFFFFFFFFFFFL   #        #L   L#",
        "############L X #  X  X  DL   L#",
        "#          #L   #        #L   L#",
        "#   T      DL   D        #L T L#",
        "#          #L   #  C  C  #L   L#",
        "#  X    X  #L   #        #L   L#",
        "#          #L   #        #LLLLL#",
        "#          #LLLL##########     #",
        "################################",
    )

    data class LightSource(
        val x: Float,
        val y: Float,
        val radius: Float,
        val r: Float,
        val g: Float,
        val b: Float,
        val requiresPower: Boolean = false,
        val flickerSpeed: Float = 0f,
    )

    val lights = listOf(
        // Courtyard moonlight & guard beacons
        LightSource(5.5f, 5.5f, 8.5f, 0.45f, 0.62f, 0.85f, false, 0f),
        LightSource(5.5f, 13.5f, 7.5f, 0.42f, 0.56f, 0.78f, false, 0f),
        LightSource(3.5f, 5.5f, 4.5f, 0.95f, 0.35f, 0.25f, false, 2.2f), // Extraction gate warning beacon
        // Barracks
        LightSource(13.5f, 7.5f, 6.0f, 0.95f, 0.60f, 0.18f, false, 4.5f),
        LightSource(13.5f, 13.5f, 6.0f, 0.95f, 0.60f, 0.18f, true, 0f),
        // Central Atrium
        LightSource(22.5f, 10.5f, 8.5f, 0.95f, 0.72f, 0.35f, true, 0f),
        LightSource(22.5f, 13.5f, 5.5f, 0.95f, 0.45f, 0.15f, false, 3.0f),
        // Power Vault (north-east)
        LightSource(22.5f, 3.5f, 8.0f, 1.0f, 0.65f, 0.12f, false, 5.0f),
        LightSource(25.5f, 3.5f, 7.5f, 0.60f, 0.95f, 0.45f, true, 0f),
        // Cryo-Lab (south center)
        LightSource(20.5f, 20.5f, 7.5f, 0.48f, 0.95f, 0.38f, false, 1.4f),
        LightSource(20.5f, 27.5f, 7.5f, 0.35f, 0.92f, 0.52f, true, 0f),
        // Command Bunker (far east lab)
        LightSource(28.5f, 20.5f, 6.5f, 0.95f, 0.58f, 0.16f, true, 0f),
        LightSource(28.5f, 26.5f, 6.5f, 0.40f, 0.85f, 1.0f, true, 0f),
        // West Vault Terminal
        LightSource(5.5f, 26.5f, 7.0f, 0.95f, 0.55f, 0.18f, true, 0f),
    )

    val zombieSpawns = listOf(
        Pair(2.5f, 2.5f),
        Pair(9.5f, 2.5f),
        Pair(2.5f, 19.5f),
        Pair(9.5f, 21.5f),
        Pair(14.5f, 3.5f),
        Pair(28.5f, 2.5f),
        Pair(28.5f, 10.5f),
        Pair(28.5f, 14.5f),
        Pair(18.5f, 28.5f),
        Pair(23.5f, 28.5f),
        Pair(2.5f, 28.5f),
        Pair(27.5f, 28.5f),
    )

    val alphaSpawn = Pair(5.5f, 11.5f)
    val bravoSpawn = Pair(22.5f, 10.5f)
    val helipadCenter = Pair(3.5f, 5.5f)
    val bossSpawn = Pair(7.5f, 4.5f)

    fun buildInitialGrid(): Array<IntArray> {
        val grid = Array(HEIGHT) { IntArray(WIDTH) }
        for (y in 0 until HEIGHT) {
            val row = RAW_LAYOUT[y]
            for (x in 0 until WIDTH) {
                grid[y][x] = when (row.getOrElse(x) { '#' }) {
                    '.' -> TILE_FLOOR_COURTYARD
                    ' ' -> TILE_FLOOR_INDOOR
                    '#' -> TILE_WALL_CONCRETE
                    'F' -> TILE_WALL_FENCE
                    'D' -> TILE_DOOR_STEEL
                    'L' -> TILE_WALL_LAB
                    'C' -> TILE_WALL_CRYO
                    'G' -> TILE_WALL_GENERATOR
                    'T' -> TILE_WALL_TERMINAL
                    'E' -> TILE_GATE_EXTRACTION
                    'W' -> TILE_WINDOW_BARRICADE
                    'X' -> TILE_CRATE
                    else -> TILE_WALL_CONCRETE
                }
            }
        }
        return grid
    }

    fun isWalkable(tile: Int): Boolean = tile == TILE_FLOOR_INDOOR || tile == TILE_FLOOR_COURTYARD

    fun isOpaque(tile: Int): Boolean = !isWalkable(tile)

    fun isOutdoor(tile: Int): Boolean = tile == TILE_FLOOR_COURTYARD

    fun buildInitialInteractables(): List<Interactable> = listOf(
        // Main Breach Doors (Courtyard -> Barracks)
        Interactable(
            id = "door_main_gate",
            type = InteractableType.DOOR,
            x = 11.5f,
            y = 12.0f,
            tileX = 11,
            tileY = 11,
            cost = 750,
            label = "MAIN GATE",
            linkedDoorTiles = listOf(11 to 11, 11 to 12),
        ),
        // Barracks -> Atrium
        Interactable(
            id = "door_atrium",
            type = InteractableType.DOOR,
            x = 16.5f,
            y = 12.0f,
            tileX = 16,
            tileY = 11,
            cost = 1000,
            label = "ATRIUM DOOR",
            linkedDoorTiles = listOf(16 to 11, 16 to 12),
        ),
        // Barracks -> Power Vault
        Interactable(
            id = "door_power_west",
            type = InteractableType.DOOR,
            x = 16.5f,
            y = 3.5f,
            tileX = 16,
            tileY = 3,
            cost = 1250,
            label = "POWER VAULT",
            linkedDoorTiles = listOf(16 to 3),
        ),
        // Atrium -> Power Vault
        Interactable(
            id = "door_power_south",
            type = InteractableType.DOOR,
            x = 21.5f,
            y = 6.5f,
            tileX = 21,
            tileY = 6,
            cost = 1250,
            label = "TURBINE DOOR",
            linkedDoorTiles = listOf(20 to 6, 26 to 6),
        ),
        // Atrium -> Cryo-Lab
        Interactable(
            id = "door_lab_entry",
            type = InteractableType.DOOR,
            x = 19.5f,
            y = 16.5f,
            tileX = 19,
            tileY = 16,
            cost = 1000,
            label = "CRYO-LAB",
            linkedDoorTiles = listOf(15 to 16, 19 to 16, 25 to 16),
        ),
        // Lab -> Command Wing & West Terminal
        Interactable(
            id = "door_command",
            type = InteractableType.DOOR,
            x = 25.5f,
            y = 19.5f,
            tileX = 25,
            tileY = 19,
            cost = 1250,
            label = "COMMAND WING",
            linkedDoorTiles = listOf(16 to 19, 25 to 19, 25 to 24),
        ),
        Interactable(
            id = "door_west_vault",
            type = InteractableType.DOOR,
            x = 11.5f,
            y = 26.5f,
            tileX = 11,
            tileY = 26,
            cost = 1000,
            label = "WEST VAULT",
            linkedDoorTiles = listOf(11 to 26, 16 to 26, 19 to 22),
        ),

        // Extraction Helipad Gate (unlocks via Story terminals)
        Interactable(
            id = "gate_extraction",
            type = InteractableType.EXTRACTION_GATE,
            x = 3.5f,
            y = 5.5f,
            tileX = 3,
            tileY = 5,
            cost = 0,
            label = "HELIPAD GATE",
            linkedDoorTiles = listOf(3 to 5),
        ),

        // Window Barricades
        Interactable(
            id = "barricade_north",
            type = InteractableType.BARRICADE,
            x = 11.5f,
            y = 8.5f,
            tileX = 11,
            tileY = 8,
            label = "BARRICADE",
            boards = 4,
            maxBoards = 4,
        ),
        Interactable(
            id = "barricade_south",
            type = InteractableType.BARRICADE,
            x = 11.5f,
            y = 15.5f,
            tileX = 11,
            tileY = 15,
            label = "BARRICADE",
            boards = 4,
            maxBoards = 4,
        ),

        // Power Switch
        Interactable(
            id = "power_switch",
            type = InteractableType.POWER_SWITCH,
            x = 24.5f,
            y = 3.5f,
            tileX = 24,
            tileY = 3,
            label = "MAIN POWER BREAKER",
        ),

        // 3 Security Terminals (Story Override)
        Interactable(
            id = "terminal_1",
            type = InteractableType.TERMINAL,
            x = 4.5f,
            y = 26.5f,
            tileX = 4,
            tileY = 26,
            label = "TERMINAL A",
        ),
        Interactable(
            id = "terminal_2",
            type = InteractableType.TERMINAL,
            x = 28.5f,
            y = 19.5f,
            tileX = 28,
            tileY = 19,
            label = "TERMINAL B",
        ),
        Interactable(
            id = "terminal_3",
            type = InteractableType.TERMINAL,
            x = 28.5f,
            y = 26.5f,
            tileX = 28,
            tileY = 26,
            label = "TERMINAL C",
        ),

        // Mystery Supply Crate
        Interactable(
            id = "mystery_box",
            type = InteractableType.MYSTERY_BOX,
            x = 22.5f,
            y = 11.5f,
            tileX = 22,
            tileY = 11,
            cost = 950,
            label = "SUPPLY CRATE",
        ),

        // Wall-Buy Weapons
        Interactable(
            id = "wall_pp19",
            type = InteractableType.WALL_BUY,
            x = 8.5f,
            y = 14.5f,
            tileX = 8,
            tileY = 14,
            cost = WeaponId.PP19_SMG.wallBuyCost,
            label = WeaponId.PP19_SMG.displayName,
            weaponId = WeaponId.PP19_SMG,
        ),
        Interactable(
            id = "wall_ak74",
            type = InteractableType.WALL_BUY,
            x = 13.5f,
            y = 6.5f,
            tileX = 13,
            tileY = 6,
            cost = WeaponId.AK74_RIFLE.wallBuyCost,
            label = WeaponId.AK74_RIFLE.displayName,
            weaponId = WeaponId.AK74_RIFLE,
        ),
        Interactable(
            id = "wall_m870",
            type = InteractableType.WALL_BUY,
            x = 19.5f,
            y = 10.5f,
            tileX = 19,
            tileY = 10,
            cost = WeaponId.TRENCH_SHOTGUN.wallBuyCost,
            label = WeaponId.TRENCH_SHOTGUN.displayName,
            weaponId = WeaponId.TRENCH_SHOTGUN,
        ),
        Interactable(
            id = "wall_rpk",
            type = InteractableType.WALL_BUY,
            x = 26.5f,
            y = 12.5f,
            tileX = 26,
            tileY = 12,
            cost = WeaponId.RPK_LMG.wallBuyCost,
            label = WeaponId.RPK_LMG.displayName,
            weaponId = WeaponId.RPK_LMG,
        ),

        // Perk Machines
        Interactable(
            id = "perk_jugg",
            type = InteractableType.PERK_MACHINE,
            x = 20.5f,
            y = 7.5f,
            tileX = 20,
            tileY = 7,
            cost = PerkType.JUGG_ARMOR.cost,
            label = PerkType.JUGG_ARMOR.title,
            perkType = PerkType.JUGG_ARMOR,
        ),
        Interactable(
            id = "perk_speed",
            type = InteractableType.PERK_MACHINE,
            x = 20.5f,
            y = 20.5f,
            tileX = 20,
            tileY = 20,
            cost = PerkType.SPEED_RELOAD.cost,
            label = PerkType.SPEED_RELOAD.title,
            perkType = PerkType.SPEED_RELOAD,
        ),
        Interactable(
            id = "perk_double",
            type = InteractableType.PERK_MACHINE,
            x = 26.5f,
            y = 20.5f,
            tileX = 26,
            tileY = 20,
            cost = PerkType.DOUBLE_FIRE.cost,
            label = PerkType.DOUBLE_FIRE.title,
            perkType = PerkType.DOUBLE_FIRE,
        ),
        Interactable(
            id = "perk_revive",
            type = InteractableType.PERK_MACHINE,
            x = 6.5f,
            y = 9.5f,
            tileX = 6,
            tileY = 9,
            cost = PerkType.QUICK_REVIVE.cost,
            label = PerkType.QUICK_REVIVE.title,
            perkType = PerkType.QUICK_REVIVE,
        ),

        // Electric Trap
        Interactable(
            id = "trap_atrium",
            type = InteractableType.ELECTRIC_TRAP,
            x = 17.5f,
            y = 12.0f,
            tileX = 17,
            tileY = 12,
            cost = 1000,
            label = "SHOCK TRAP",
        ),

        // Collectible Story Intel Logs
        Interactable(
            id = "intel_01",
            type = InteractableType.INTEL_LOG,
            x = 4.5f,
            y = 15.5f,
            tileX = 4,
            tileY = 15,
            label = "INTEL LOG-1979-A",
            intelId = "intel_01",
        ),
        Interactable(
            id = "intel_02",
            type = InteractableType.INTEL_LOG,
            x = 22.5f,
            y = 24.5f,
            tileX = 22,
            tileY = 24,
            label = "INTEL LOG-1979-B",
            intelId = "intel_02",
        ),
        Interactable(
            id = "intel_03",
            type = InteractableType.INTEL_LOG,
            x = 20.5f,
            y = 2.5f,
            tileX = 20,
            tileY = 2,
            label = "INTEL LOG-1979-C",
            intelId = "intel_03",
        ),
        Interactable(
            id = "intel_04",
            type = InteractableType.INTEL_LOG,
            x = 28.5f,
            y = 23.5f,
            tileX = 28,
            tileY = 23,
            label = "INTEL LOG-1979-D",
            intelId = "intel_04",
        ),
    )
}
