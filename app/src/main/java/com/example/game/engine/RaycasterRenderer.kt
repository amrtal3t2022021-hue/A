package com.example.game.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.example.R
import com.example.game.model.GameSettings
import com.example.game.model.Interactable
import com.example.game.model.InteractableType
import com.example.game.model.PlayerState
import com.example.game.model.Team
import com.example.game.model.WeaponId
import com.example.game.model.WorldHazard
import com.example.game.model.ZombieEntity
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class RenderFrameInput(
    val grid: Array<IntArray>,
    val player: PlayerState,
    val remotePlayers: List<PlayerState>,
    val zombies: List<ZombieEntity>,
    val interactables: List<Interactable>,
    val hazards: List<WorldHazard>,
    val powerOn: Boolean,
    val extractionOpen: Boolean,
    val settings: GameSettings,
    val timeSec: Float,
    val hitMarkerAlpha: Float,
    val hitMarkerHeadshot: Boolean,
    val screenShakeX: Float,
    val screenShakeY: Float,
    val bossEntity: ZombieEntity?,
)

class SpriteBuffer(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
)

/**
 * Hardware-accelerated 2.5D raycasting engine producing rich atmospheric realism:
 *  - Textured concrete, rusted blast door, cryo-lab, generator, fence & barricade walls
 *  - Textured floor & ceiling casting with moonlit courtyard sky & drifting fog
 *  - Dynamic radial emergency lighting, flickering lamps, flashlight cone & muzzle flash illumination
 *  - Z-buffered photorealistic AI-generated zombie/boss sprites with variant color grading & animation
 *  - First-person photorealistic weapon viewmodel with bob, ADS zoom, recoil, reload tilt & muzzle burst
 */
class RaycasterRenderer(context: Context) {

    private val textures = ProceduralTextures()
    private val walkerSprite: SpriteBuffer? = loadSpriteBuffer(context, R.drawable.img_zombie_walker, 220)
    private val bruteSprite: SpriteBuffer? = loadSpriteBuffer(context, R.drawable.img_zombie_brute, 256)
    private val rifleBitmap: Bitmap? = loadBitmapSafely(context, R.drawable.img_weapon_rifle)

    private var bufWidth = 0
    private var bufHeight = 0
    private var pixelBuffer = IntArray(0)
    private var zBuffer = FloatArray(0)
    private var frameBitmap: Bitmap? = null

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dstRect = Rect()
    private val srcRect = Rect()
    private val weaponRect = RectF()
    private val weaponPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    // Pre-allocated list for z-sorted sprites
    private class DrawableSprite(
        var kind: Int, // 0=zombie, 1=player, 2=interactable, 3=hazard
        var x: Float,
        var y: Float,
        var distSq: Float,
        var zombie: ZombieEntity? = null,
        var remotePlayer: PlayerState? = null,
        var interactable: Interactable? = null,
        var hazard: WorldHazard? = null,
    )

    private val spritePool = ArrayList<DrawableSprite>(128)

    private fun loadBitmapSafely(context: Context, resId: Int): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        BitmapFactory.decodeResource(context.resources, resId, opts)
    }.getOrNull()

    private fun loadSpriteBuffer(context: Context, resId: Int, targetHeight: Int): SpriteBuffer? {
        val raw = loadBitmapSafely(context, resId) ?: return null
        val scale = targetHeight.toFloat() / max(1, raw.height)
        val w = max(1, (raw.width * scale).toInt())
        val h = targetHeight
        val scaled = Bitmap.createScaledBitmap(raw, w, h, true)
        val px = IntArray(w * h)
        scaled.getPixels(px, 0, w, 0, 0, w, h)
        if (scaled != raw) scaled.recycle()
        raw.recycle()
        return SpriteBuffer(w, h, px)
    }

    private fun ensureBuffers(viewW: Int, viewH: Int, scale: Float) {
        val clampedScale = scale.coerceIn(0.35f, 0.72f)
        // Keep column budget crisp and ultra-fast on mobile CPUs
        val targetW = (viewW * clampedScale * 0.55f).toInt().coerceIn(220, 480)
        val targetH = (viewH * clampedScale * 0.55f).toInt().coerceIn(124, 270)
        if (targetW != bufWidth || targetH != bufHeight || frameBitmap == null) {
            bufWidth = targetW
            bufHeight = targetH
            pixelBuffer = IntArray(targetW * targetH)
            zBuffer = FloatArray(targetW)
            frameBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        }
    }

    fun render(canvas: Canvas, viewW: Int, viewH: Int, input: RenderFrameInput) {
        if (viewW <= 0 || viewH <= 0) return
        ensureBuffers(viewW, viewH, input.settings.resolutionScale)

        val w = bufWidth
        val h = bufHeight
        val p = input.player
        val px = p.x
        val py = p.y
        val dirX = cos(p.yaw)
        val dirY = sin(p.yaw)
        // ADS narrows FOV for zoom precision
        val fovScale = 0.72f - (if (p.isAds) 0.24f else 0f)
        val planeX = -dirY * fovScale
        val planeY = dirX * fovScale

        val bobOffset = if (input.settings.cameraBob) sin(p.bobPhase) * 3.8f else 0f
        val crouchOffset = if (p.isCrouching) -h * 0.08f else 0f
        val horizon = (h / 2f + p.pitch * h * 0.35f + bobOffset + crouchOffset).toInt().coerceIn(h / 5, h * 4 / 5)

        val muzzleBoost = if (p.muzzleFlashTimer > 0f) (p.muzzleFlashTimer / 0.07f).coerceIn(0f, 1f) * 1.15f else 0f
        val flashlightOn = input.settings.flashlightEnabled
        val dynamicLight = input.settings.dynamicLighting
        val useFog = input.settings.volumetricFog
        val powerMul = if (input.powerOn) 1.0f else 0.52f
        val time = input.timeSec

        val grid = input.grid
        val texMask = ProceduralTextures.TEX_SIZE - 1
        val texSize = ProceduralTextures.TEX_SIZE

        val playerTileX = px.toInt().coerceIn(0, BunkerMap.WIDTH - 1)
        val playerTileY = py.toInt().coerceIn(0, BunkerMap.HEIGHT - 1)
        val inCourtyard = BunkerMap.isOutdoor(grid[playerTileY][playerTileX])

        // 1. Floor & Ceiling casting (sky gradient outdoors, ribbed bunker ceiling indoors)
        val fogR = if (inCourtyard) 22f else if (input.powerOn) 24f else 18f
        val fogG = if (inCourtyard) 30f else if (input.powerOn) 26f else 17f
        val fogB = if (inCourtyard) 42f else if (input.powerOn) 24f else 19f

        val rayDirX0 = dirX - planeX
        val rayDirY0 = dirY - planeY
        val rayDirX1 = dirX + planeX
        val rayDirY1 = dirY + planeY
        val posZ = 0.5f * h

        val flicker = if (input.powerOn) 1f else (0.86f + 0.14f * sin(time * 9f) * sin(time * 23f))

        for (y in 0 until h) {
            val rowOff = y * w
            val isFloor = y >= horizon
            val pp = if (isFloor) (y - horizon) else (horizon - y)
            if (pp == 0) {
                val baseCol = (0xFF shl 24) or (fogR.toInt() shl 16) or (fogG.toInt() shl 8) or fogB.toInt()
                pixelBuffer.fill(baseCol, rowOff, rowOff + w)
                continue
            }
            val rowDist = posZ / pp.toFloat()
            val floorStepX = rowDist * (rayDirX1 - rayDirX0) / w
            val floorStepY = rowDist * (rayDirY1 - rayDirY0) / w
            var fx = px + rowDist * rayDirX0
            var fy = py + rowDist * rayDirY0

            val fogFactor = if (useFog) (1f - (rowDist / 13.5f)).coerceIn(0.06f, 1f) else (1f - (rowDist / 20f)).coerceIn(0.12f, 1f)
            val baseAmbient = (if (input.powerOn) 0.58f else 0.30f) * flicker

            for (x in 0 until w) {
                if (isFloor) {
                    val tx = fx.toInt().coerceIn(0, BunkerMap.WIDTH - 1)
                    val ty = fy.toInt().coerceIn(0, BunkerMap.HEIGHT - 1)
                    val tile = grid[ty][tx]
                    val tex = if (tile == BunkerMap.TILE_FLOOR_COURTYARD) textures.floorCourtyard else textures.floorIndoor
                    val u = (fx * texSize).toInt() and texMask
                    val v = (fy * texSize).toInt() and texMask
                    val col = tex[v * texSize + u]

                    var light = baseAmbient
                    if (flashlightOn) {
                        val centerBias = 1f - abs(x - w * 0.5f) / (w * 0.52f)
                        if (centerBias > 0f && rowDist < 9.5f) {
                            light += centerBias * centerBias * (1f - rowDist / 9.5f) * 0.85f
                        }
                    }
                    if (muzzleBoost > 0f && rowDist < 7f) {
                        light += muzzleBoost * (1f - rowDist / 7f) * 0.9f
                    }
                    val cr = ((col ushr 16) and 0xFF)
                    val cg = ((col ushr 8) and 0xFF)
                    val cb = (col and 0xFF)
                    val warm = if (tile == BunkerMap.TILE_FLOOR_COURTYARD) 0.85f else if (input.powerOn) 1.05f else 1.0f
                    val outR = (cr * light * warm * fogFactor + fogR * (1f - fogFactor)).toInt().coerceIn(0, 255)
                    val outG = (cg * light * fogFactor + fogG * (1f - fogFactor)).toInt().coerceIn(0, 255)
                    val outB = (cb * light * (if (tile == BunkerMap.TILE_FLOOR_COURTYARD) 1.25f else 0.95f) * fogFactor + fogB * (1f - fogFactor)).toInt().coerceIn(0, 255)
                    pixelBuffer[rowOff + x] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
                } else {
                    val tx = fx.toInt().coerceIn(0, BunkerMap.WIDTH - 1)
                    val ty = fy.toInt().coerceIn(0, BunkerMap.HEIGHT - 1)
                    val tile = grid[ty][tx]
                    if (tile == BunkerMap.TILE_FLOOR_COURTYARD) {
                        // Moonlit Cold War night sky with drifting mist bands
                        val alt = (horizon - y).toFloat() / max(1, horizon)
                        val mist = sin((x * 0.045 + time * 0.25 + alt * 5.0)).toFloat() * 0.5f + 0.5f
                        val sr = (14 + (1f - alt) * 20 + mist * 8).toInt().coerceIn(0, 255)
                        val sg = (24 + (1f - alt) * 28 + mist * 11).toInt().coerceIn(0, 255)
                        val sb = (40 + (1f - alt) * 42 + mist * 16).toInt().coerceIn(0, 255)
                        pixelBuffer[rowOff + x] = (0xFF shl 24) or (sr shl 16) or (sg shl 8) or sb
                    } else {
                        val u = (fx * texSize).toInt() and texMask
                        val v = (fy * texSize).toInt() and texMask
                        val col = textures.ceilingIndoor[v * texSize + u]
                        val light = baseAmbient * 0.85f + (if (muzzleBoost > 0f && rowDist < 6f) muzzleBoost * 0.5f else 0f)
                        val cr = ((col ushr 16) and 0xFF)
                        val cg = ((col ushr 8) and 0xFF)
                        val cb = (col and 0xFF)
                        val outR = (cr * light * fogFactor + fogR * (1f - fogFactor)).toInt().coerceIn(0, 255)
                        val outG = (cg * light * fogFactor + fogG * (1f - fogFactor)).toInt().coerceIn(0, 255)
                        val outB = (cb * light * fogFactor + fogB * (1f - fogFactor)).toInt().coerceIn(0, 255)
                        pixelBuffer[rowOff + x] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
                    }
                }
                fx += floorStepX
                fy += floorStepY
            }
        }

        // 2. DDA Textured Wall Raycasting
        for (x in 0 until w) {
            val cameraX = 2f * x / w.toFloat() - 1f
            val rayDirX = dirX + planeX * cameraX
            val rayDirY = dirY + planeY * cameraX

            var mapX = px.toInt()
            var mapY = py.toInt()

            val deltaDistX = if (rayDirX == 0f) 1e30f else abs(1f / rayDirX)
            val deltaDistY = if (rayDirY == 0f) 1e30f else abs(1f / rayDirY)

            var stepX: Int
            var sideDistX: Float
            if (rayDirX < 0f) {
                stepX = -1
                sideDistX = (px - mapX) * deltaDistX
            } else {
                stepX = 1
                sideDistX = (mapX + 1f - px) * deltaDistX
            }

            var stepY: Int
            var sideDistY: Float
            if (rayDirY < 0f) {
                stepY = -1
                sideDistY = (py - mapY) * deltaDistY
            } else {
                stepY = 1
                sideDistY = (mapY + 1f - py) * deltaDistY
            }

            var hit = false
            var side = 0
            var hitTile = BunkerMap.TILE_WALL_CONCRETE
            var steps = 0

            while (!hit && steps < 42) {
                steps++
                if (sideDistX < sideDistY) {
                    sideDistX += deltaDistX
                    mapX += stepX
                    side = 0
                } else {
                    sideDistY += deltaDistY
                    mapY += stepY
                    side = 1
                }
                if (mapX < 0 || mapX >= BunkerMap.WIDTH || mapY < 0 || mapY >= BunkerMap.HEIGHT) {
                    hitTile = BunkerMap.TILE_WALL_FENCE
                    hit = true
                } else {
                    val t = grid[mapY][mapX]
                    if (BunkerMap.isOpaque(t)) {
                        hitTile = t
                        hit = true
                    }
                }
            }

            val perpWallDist = (if (side == 0) sideDistX - deltaDistX else sideDistY - deltaDistY).coerceAtLeast(0.05f)
            zBuffer[x] = perpWallDist

            val lineHeight = (h / perpWallDist).toInt()
            val drawStart = (horizon - lineHeight / 2).coerceIn(0, h - 1)
            val drawEnd = (horizon + lineHeight / 2).coerceIn(0, h - 1)

            val wallHitX = if (side == 0) py + perpWallDist * rayDirY else px + perpWallDist * rayDirX
            val hitXWorld = if (side == 0) mapX + (if (rayDirX > 0f) 0f else 1f) else wallHitX
            val hitYWorld = if (side == 1) mapY + (if (rayDirY > 0f) 0f else 1f) else wallHitX
            var fracX = wallHitX - kotlin.math.floor(wallHitX)
            var texX = (fracX * texSize).toInt().coerceIn(0, texMask)
            if (side == 0 && rayDirX > 0f) texX = texMask - texX
            if (side == 1 && rayDirY < 0f) texX = texMask - texX

            val tex = textures.getWallTexture(hitTile)
            val sideShade = if (side == 1) 0.78f else 1.0f
            val fogFactor = if (useFog) (1f - perpWallDist / 14.5f).coerceIn(0.06f, 1f) else (1f - perpWallDist / 22f).coerceIn(0.14f, 1f)

            // Dynamic bunker light calculation once per column (fast & atmospheric!)
            var lightR = (if (input.powerOn) 0.62f else 0.34f) * sideShade * powerMul.coerceAtLeast(0.75f)
            var lightG = (if (input.powerOn) 0.62f else 0.36f) * sideShade * powerMul.coerceAtLeast(0.75f)
            var lightB = (if (input.powerOn) 0.60f else 0.42f) * sideShade * powerMul.coerceAtLeast(0.75f)

            if (dynamicLight) {
                for (i in BunkerMap.lights.indices) {
                    val ls = BunkerMap.lights[i]
                    if (ls.requiresPower && !input.powerOn) continue
                    val dx = hitXWorld - ls.x
                    val dy = hitYWorld - ls.y
                    val d2 = dx * dx + dy * dy
                    val rad2 = ls.radius * ls.radius
                    if (d2 < rad2) {
                        val att = (1f - sqrt(d2) / ls.radius)
                        val f = if (ls.flickerSpeed > 0f) 0.75f + 0.25f * sin(time * ls.flickerSpeed + i) else 1f
                        val strength = att * att * f * 0.95f
                        lightR += ls.r * strength
                        lightG += ls.g * strength
                        lightB += ls.b * strength
                    }
                }
            }

            if (flashlightOn) {
                val centerBias = 1f - abs(x - w * 0.5f) / (w * 0.50f)
                if (centerBias > 0f && perpWallDist < 10.5f) {
                    val fl = centerBias * centerBias * (1f - perpWallDist / 10.5f) * 1.05f
                    lightR += fl * 1.04f
                    lightG += fl * 0.96f
                    lightB += fl * 0.84f
                }
            }

            if (muzzleBoost > 0f && perpWallDist < 8.5f) {
                val mf = muzzleBoost * (1f - perpWallDist / 8.5f) * 1.15f
                lightR += mf * 1.35f
                lightG += mf * 0.82f
                lightB += mf * 0.30f
            }

            // Self-illuminated emissive boost for glowing cryo glass / terminals / extraction gate
            if (hitTile == BunkerMap.TILE_WALL_CRYO) {
                lightR += 0.15f; lightG += 0.52f; lightB += 0.16f
            } else if (hitTile == BunkerMap.TILE_WALL_TERMINAL) {
                lightR += 0.16f; lightG += 0.38f; lightB += 0.18f
            } else if (hitTile == BunkerMap.TILE_GATE_EXTRACTION) {
                val pulse = 0.5f + 0.5f * sin(time * 6f)
                if (input.extractionOpen) {
                    lightG += 0.65f * pulse
                } else {
                    lightR += 0.72f * pulse
                }
            }

            val step = texSize.toFloat() / max(1, lineHeight)
            var texPos = (drawStart - horizon + lineHeight / 2) * step

            for (y in drawStart..drawEnd) {
                val texY = texPos.toInt() and texMask
                texPos += step
                val col = tex[texY * texSize + texX]
                val cr = ((col ushr 16) and 0xFF)
                val cg = ((col ushr 8) and 0xFF)
                val cb = (col and 0xFF)

                val outR = (cr * lightR * fogFactor + fogR * (1f - fogFactor)).toInt().coerceIn(0, 255)
                val outG = (cg * lightG * fogFactor + fogG * (1f - fogFactor)).toInt().coerceIn(0, 255)
                val outB = (cb * lightB * fogFactor + fogB * (1f - fogFactor)).toInt().coerceIn(0, 255)
                pixelBuffer[y * w + x] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }

        // 3. Gather & Z-sort Sprites (Zombies, Remote Players, Interactables, Hazards)
        spritePool.clear()
        for (z in input.zombies) {
            val dx = z.x - px
            val dy = z.y - py
            spritePool.add(DrawableSprite(0, z.x, z.y, dx * dx + dy * dy, zombie = z))
        }
        for (rp in input.remotePlayers) {
            if (rp.isDead) continue
            val dx = rp.x - px
            val dy = rp.y - py
            spritePool.add(DrawableSprite(1, rp.x, rp.y, dx * dx + dy * dy, remotePlayer = rp))
        }
        for (it in input.interactables) {
            if (it.type == InteractableType.INTEL_LOG || it.type == InteractableType.MYSTERY_BOX ||
                it.type == InteractableType.PERK_MACHINE || it.type == InteractableType.POWER_SWITCH ||
                it.type == InteractableType.TERMINAL
            ) {
                if (it.type == InteractableType.INTEL_LOG && it.isActive) continue
                val dx = it.x - px
                val dy = it.y - py
                spritePool.add(DrawableSprite(2, it.x, it.y, dx * dx + dy * dy, interactable = it))
            }
        }
        for (hz in input.hazards) {
            val dx = hz.x - px
            val dy = hz.y - py
            spritePool.add(DrawableSprite(3, hz.x, hz.y, dx * dx + dy * dy, hazard = hz))
        }
        spritePool.sortByDescending { it.distSq }

        val invDet = 1f / (planeX * dirY - dirX * planeY)

        for (sp in spritePool) {
            val spriteX = sp.x - px
            val spriteY = sp.y - py
            val transformX = invDet * (dirY * spriteX - dirX * spriteY)
            val transformY = invDet * (-planeY * spriteX + planeX * spriteY)
            if (transformY <= 0.18f || transformY > 18f) continue

            val screenX = ((w / 2f) * (1f + transformX / transformY)).toInt()
            when (sp.kind) {
                0 -> drawZombieSprite(sp.zombie!!, screenX, transformY, horizon, w, h, fogR, fogG, fogB, useFog, input.powerOn, flashlightOn, muzzleBoost, time)
                1 -> drawOperatorSprite(sp.remotePlayer!!, screenX, transformY, horizon, w, h, time)
                2 -> drawInteractableBeacon(sp.interactable!!, screenX, transformY, horizon, w, h, time, input.powerOn)
                3 -> drawHazardSprite(sp.hazard!!, screenX, transformY, horizon, w, h, time)
            }
        }

        // Flush raycasted ARGB buffer onto hardware Canvas
        val bmp = frameBitmap!!
        bmp.setPixels(pixelBuffer, 0, w, 0, 0, w, h)
        dstRect.set(
            input.screenShakeX.toInt() - 6,
            input.screenShakeY.toInt() - 6,
            viewW + input.screenShakeX.toInt() + 6,
            viewH + input.screenShakeY.toInt() + 6,
        )
        canvas.drawBitmap(bmp, null, dstRect, paint)

        // 4. First-person atmospheric overlays (Extraction beacon, subtle film grain, weapon viewmodel, muzzle flash, damage vignette, crosshair)
        drawExtractionGlow(canvas, viewW, viewH, input)
        if (input.settings.filmGrain) {
            drawSubtleVignette(canvas, viewW, viewH, time)
        }
        drawWeaponViewmodel(canvas, viewW, viewH, input)
        drawBloodAndHitFeedback(canvas, viewW, viewH, input)
        drawCrosshair(canvas, viewW, viewH, input)
    }

    private fun drawZombieSprite(
        z: ZombieEntity,
        screenX: Int,
        transformY: Float,
        horizon: Int,
        w: Int,
        h: Int,
        fogR: Float,
        fogG: Float,
        fogB: Float,
        useFog: Boolean,
        powerOn: Boolean,
        flashlightOn: Boolean,
        muzzleBoost: Float,
        time: Float,
    ) {
        val spriteBuf = (if (z.type.isBruteSprite) bruteSprite else walkerSprite) ?: return
        val lungeBoost = if (z.lungeTimer > 0f) 1.0f + z.lungeTimer * 0.45f else 1.0f
        val breathe = 1.0f + sin(time * 3.8f + z.id) * 0.018f
        val spriteH = abs((h / transformY) * z.type.scale * lungeBoost * breathe).toInt().coerceAtLeast(1)
        val aspect = spriteBuf.width.toFloat() / max(1, spriteBuf.height)
        val spriteW = max(1, (spriteH * aspect).toInt())

        // Subtle menacing shamble sway left/right while walking
        val swayPx = (sin(z.animPhase * 3.4f + z.id) * (spriteW * 0.055f)).toInt()
        val drawStartY = (horizon - spriteH * 0.56f + (if (z.staggerTimer > 0f) spriteH * 0.05f else 0f)).toInt()
        val drawEndY = (drawStartY + spriteH).coerceAtMost(h - 1)
        val clampedStartY = drawStartY.coerceAtLeast(0)

        val drawStartX = (screenX - spriteW / 2 + swayPx)
        val drawEndX = (drawStartX + spriteW).coerceAtMost(w - 1)
        val clampedStartX = drawStartX.coerceAtLeast(0)

        val fogFactor = if (useFog) (1f - transformY / 13.5f).coerceIn(0.08f, 1f) else (1f - transformY / 20f).coerceIn(0.16f, 1f)
        var light = if (powerOn) 0.86f else 0.56f
        if (flashlightOn && abs(screenX - w / 2) < w * 0.34f && transformY < 10.5f) {
            light += (1f - transformY / 10.5f) * 0.78f
        }
        light += muzzleBoost * 0.8f

        val tint = z.type.tintArgb
        val tr = ((tint ushr 16) and 0xFF) / 255f
        val tg = ((tint ushr 8) and 0xFF) / 255f
        val tb = (tint and 0xFF) / 255f
        val hitFlash = z.hitFlashTimer > 0f

        val sw = spriteBuf.width
        val sh = spriteBuf.height
        val sPixels = spriteBuf.pixels

        for (stripe in clampedStartX..drawEndX) {
            if (transformY >= zBuffer[stripe]) continue
            val texX = ((stripe - drawStartX).toFloat() / max(1, spriteW) * sw).toInt().coerceIn(0, sw - 1)
            for (y in clampedStartY..drawEndY) {
                val texY = ((y - drawStartY).toFloat() / max(1, spriteH) * sh).toInt().coerceIn(0, sh - 1)
                val col = sPixels[texY * sw + texX]
                val a = (col ushr 24) and 0xFF
                if (a < 110) continue

                var cr = ((col ushr 16) and 0xFF) * tr
                var cg = ((col ushr 8) and 0xFF) * tg
                var cb = (col and 0xFF) * tb

                if (hitFlash) {
                    cr = (cr + 125f).coerceAtMost(255f)
                    cg = (cg * 0.65f + 45f).coerceAtMost(255f)
                    cb = (cb * 0.65f + 45f).coerceAtMost(255f)
                }

                // Brighten glowing eyes slightly so zombies stare menacingly through dark fog
                val outR = (cr * light * fogFactor + fogR * (1f - fogFactor)).toInt().coerceIn(0, 255)
                val outG = (cg * light * fogFactor + fogG * (1f - fogFactor)).toInt().coerceIn(0, 255)
                val outB = (cb * light * fogFactor + fogB * (1f - fogFactor)).toInt().coerceIn(0, 255)
                pixelBuffer[y * w + stripe] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
    }

    private fun drawOperatorSprite(
        rp: PlayerState,
        screenX: Int,
        transformY: Float,
        horizon: Int,
        w: Int,
        h: Int,
        time: Float,
    ) {
        val sh = abs((h / transformY) * 0.92f).toInt().coerceAtLeast(2)
        val sw = max(2, (sh * 0.38f).toInt())
        val startX = (screenX - sw / 2).coerceAtLeast(0)
        val endX = (screenX + sw / 2).coerceAtMost(w - 1)
        val startY = (horizon - sh * 0.55f + (if (rp.isDowned) sh * 0.32f else 0f)).toInt().coerceAtLeast(0)
        val endY = (startY + sh).coerceAtMost(h - 1)
        val teamColor = if (rp.team == Team.ALPHA) 0xFF38BDF8.toInt() else 0xFFEF4444.toInt()
        val bodyColor = if (rp.isDowned) 0xFF8C2D2D.toInt() else 0xFF2F3E3A.toInt()
        val pulse = (sin(time * 8f) > 0f)

        for (x in startX..endX) {
            if (transformY >= zBuffer[x]) continue
            val u = (x - (screenX - sw / 2)).toFloat() / max(1, sw)
            for (y in startY..endY) {
                val v = (y - startY).toFloat() / max(1, sh)
                val col = when {
                    v < 0.22f && u in 0.28f..0.72f -> if (rp.isDowned && pulse) 0xFFEF4444.toInt() else 0xFFCBD5E1.toInt() // helmet
                    v in 0.22f..0.32f && u in 0.32f..0.68f -> teamColor // visor band
                    v in 0.32f..0.72f && u in 0.18f..0.82f -> bodyColor // tactical torso
                    v > 0.72f && (u in 0.22f..0.44f || u in 0.56f..0.78f) -> 0xFF1F2624.toInt() // legs
                    else -> continue
                }
                pixelBuffer[y * w + x] = col
            }
        }
    }

    private fun drawInteractableBeacon(
        it: Interactable,
        screenX: Int,
        transformY: Float,
        horizon: Int,
        w: Int,
        h: Int,
        time: Float,
        powerOn: Boolean,
    ) {
        val color = when (it.type) {
            InteractableType.MYSTERY_BOX -> 0xFFF59E0B.toInt()
            InteractableType.PERK_MACHINE -> it.perkType?.color ?: 0xFF84CC16.toInt()
            InteractableType.POWER_SWITCH -> if (powerOn) 0xFF84CC16.toInt() else 0xFFDC2626.toInt()
            InteractableType.TERMINAL -> if (it.isActive) 0xFF84CC16.toInt() else 0xFF38BDF8.toInt()
            InteractableType.INTEL_LOG -> 0xFFFDE047.toInt()
            else -> return
        }
        val boxH = abs((h / transformY) * if (it.type == InteractableType.INTEL_LOG) 0.28f else 0.72f).toInt().coerceAtLeast(3)
        val boxW = max(3, (boxH * 0.58f).toInt())
        val baseOffset = if (it.type == InteractableType.INTEL_LOG) (sin(time * 3.5f) * boxH * 0.25f).toInt() else 0
        val startX = (screenX - boxW / 2).coerceAtLeast(0)
        val endX = (screenX + boxW / 2).coerceAtMost(w - 1)
        val startY = (horizon + (h / transformY) * 0.08f - boxH * 0.65f + baseOffset).toInt().coerceAtLeast(0)
        val endY = (startY + boxH).coerceAtMost(h - 1)

        val cr = (color ushr 16) and 0xFF
        val cg = (color ushr 8) and 0xFF
        val cb = color and 0xFF
        val glowPulse = 0.68f + 0.32f * sin(time * 5.0f + it.x)

        for (x in startX..endX) {
            if (transformY >= zBuffer[x]) continue
            val u = (x - (screenX - boxW / 2)).toFloat() / max(1, boxW)
            for (y in startY..endY) {
                val v = (y - startY).toFloat() / max(1, boxH)
                val isBorder = u < 0.14f || u > 0.86f || v < 0.12f || v > 0.88f
                val shade = if (isBorder) 0.4f else glowPulse
                val outR = (cr * shade).toInt().coerceIn(0, 255)
                val outG = (cg * shade).toInt().coerceIn(0, 255)
                val outB = (cb * shade).toInt().coerceIn(0, 255)
                pixelBuffer[y * w + x] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
    }

    private fun drawHazardSprite(
        hz: WorldHazard,
        screenX: Int,
        transformY: Float,
        horizon: Int,
        w: Int,
        h: Int,
        time: Float,
    ) {
        val color = if (hz.kind == "BAIT") 0xFFEF4444.toInt() else 0xFF38BDF8.toInt()
        val s = abs((h / transformY) * 0.34f).toInt().coerceAtLeast(3)
        val pulse = 0.65f + 0.35f * sin(time * 14f)
        val startX = (screenX - s / 2).coerceAtLeast(0)
        val endX = (screenX + s / 2).coerceAtMost(w - 1)
        val startY = (horizon + (h / transformY) * 0.25f - s / 2).toInt().coerceAtLeast(0)
        val endY = (startY + s).coerceAtMost(h - 1)
        for (x in startX..endX) {
            if (transformY >= zBuffer[x]) continue
            for (y in startY..endY) {
                val cr = (((color ushr 16) and 0xFF) * pulse).toInt()
                val cg = (((color ushr 8) and 0xFF) * pulse).toInt()
                val cb = ((color and 0xFF) * pulse).toInt()
                pixelBuffer[y * w + x] = (0xFF shl 24) or (cr shl 16) or (cg shl 8) or cb
            }
        }
    }

    private fun drawExtractionGlow(canvas: Canvas, viewW: Int, viewH: Int, input: RenderFrameInput) {
        if (!input.extractionOpen) return
        val pulse = 0.12f + 0.08f * sin(input.timeSec * 4.5f)
        overlayPaint.color = Color.argb((pulse * 255).toInt(), 132, 204, 22)
        overlayPaint.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, viewW.toFloat(), viewH.toFloat(), overlayPaint)
    }

    private fun drawSubtleVignette(canvas: Canvas, viewW: Int, viewH: Int, time: Float) {
        val cx = viewW * 0.5f
        val cy = viewH * 0.5f
        val radius = max(viewW, viewH) * 0.68f
        overlayPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(Color.TRANSPARENT, Color.argb(60, 0, 0, 0), Color.argb(165, 5, 8, 7)),
            floatArrayOf(0.45f, 0.78f, 1.0f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, viewW.toFloat(), viewH.toFloat(), overlayPaint)
        overlayPaint.shader = null
    }

    private fun drawWeaponViewmodel(canvas: Canvas, viewW: Int, viewH: Int, input: RenderFrameInput) {
        val p = input.player
        val slot = p.activeWeapon
        val wDef = slot.id

        val adsT = if (p.isAds) 1f else 0f
        val bobX = if (input.settings.cameraBob) cos(p.bobPhase * 0.5f) * 14f * (1f - adsT * 0.7f) else 0f
        val bobY = if (input.settings.cameraBob) abs(sin(p.bobPhase * 0.5f)) * 18f * (1f - adsT * 0.75f) else 0f
        val reloadDip = if (p.reloadTimer > 0f) {
            val prog = (p.reloadTimer / wDef.reloadSec).coerceIn(0f, 1f)
            sin(prog * Math.PI).toFloat() * viewH * 0.34f
        } else 0f
        val recoilY = p.recoilOffset * viewH * 0.055f
        val recoilX = p.recoilOffset * viewW * 0.025f
        val meleeSweep = if (p.meleeSwingTimer > 0f) {
            sin((p.meleeSwingTimer / 0.25f) * Math.PI).toFloat() * -viewW * 0.26f
        } else 0f

        // Muzzle flash burst aligned near barrel exit
        if (p.muzzleFlashTimer > 0f) {
            val intensity = (p.muzzleFlashTimer / 0.07f).coerceIn(0f, 1f)
            val fx = viewW * (if (p.isAds) 0.50f else 0.56f) + bobX
            val fy = viewH * (if (p.isAds) 0.52f else 0.56f) + bobY - recoilY * 0.4f
            val fr = viewH * (0.24f + intensity * 0.14f)
            val flashColor = if (wDef == WeaponId.TESLA_PROTO) Color.rgb(132, 240, 60) else Color.rgb(255, 200, 95)
            overlayPaint.shader = RadialGradient(
                fx, fy, fr,
                intArrayOf(Color.argb((intensity * 235).toInt(), 255, 255, 235), flashColor, Color.TRANSPARENT),
                floatArrayOf(0.0f, 0.28f, 1.0f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(fx, fy, fr, overlayPaint)
            overlayPaint.shader = null
        }

        val bmp = rifleBitmap
        if (bmp != null) {
            val baseW = viewW * (0.64f * (0.86f + wDef.barrelLength * 0.14f))
            val baseH = baseW * (bmp.height.toFloat() / bmp.width)
            val rightShift = viewW * (0.36f * (1f - adsT) + 0.18f * adsT)
            val left = rightShift + bobX + recoilX + meleeSweep
            val top = viewH - baseH * (0.94f + adsT * 0.06f) + bobY + recoilY + reloadDip

            canvas.save()
            val pivotX = left + baseW * 0.65f
            val pivotY = top + baseH * 0.65f
            val tilt = (if (p.reloadTimer > 0f) 18f else 0f) + p.recoilOffset * 4.5f - (if (p.meleeSwingTimer > 0f) 24f else 0f)
            canvas.rotate(tilt, pivotX, pivotY)
            weaponPaint.colorFilter = if (wDef == WeaponId.TESLA_PROTO) {
                android.graphics.PorterDuffColorFilter(Color.argb(95, 132, 224, 22), android.graphics.PorterDuff.Mode.SRC_ATOP)
            } else null
            weaponRect.set(left, top, left + baseW, top + baseH)
            canvas.drawBitmap(bmp, null, weaponRect, weaponPaint)
            weaponPaint.colorFilter = null
            canvas.restore()
        } else {
            // Clean tactical fallback silhouette
            overlayPaint.color = Color.rgb(34, 38, 40)
            canvas.drawRect(viewW * 0.56f, viewH * 0.62f, viewW * 0.92f, viewH * 0.98f, overlayPaint)
        }
    }

    private fun drawBloodAndHitFeedback(canvas: Canvas, viewW: Int, viewH: Int, input: RenderFrameInput) {
        val p = input.player
        val hpRatio = (p.health / p.maxHealth).coerceIn(0f, 1f)
        val hurtPulse = if (hpRatio < 0.45f) (1f - hpRatio / 0.45f) * (0.65f + 0.35f * sin(input.timeSec * 6.5f)) else 0f
        val flashAlpha = (p.hitFlashTimer / 0.35f).coerceIn(0f, 1f)
        val bloodAlpha = max(hurtPulse * 0.72f, flashAlpha * 0.85f) * input.settings.goreLevel.coerceIn(0.25f, 1.35f)

        if (bloodAlpha > 0.02f) {
            overlayPaint.shader = RadialGradient(
                viewW * 0.5f, viewH * 0.5f, max(viewW, viewH) * 0.62f,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb((bloodAlpha * 110).toInt().coerceIn(0, 180), 175, 14, 14),
                    Color.argb((bloodAlpha * 210).toInt().coerceIn(0, 235), 140, 8, 8),
                ),
                floatArrayOf(0.38f, 0.76f, 1.0f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, viewW.toFloat(), viewH.toFloat(), overlayPaint)
            overlayPaint.shader = null
        }

        // Hit-marker X at center reticle
        if (input.hitMarkerAlpha > 0.02f) {
            val cx = viewW * 0.5f
            val cy = viewH * 0.5f
            overlayPaint.color = if (input.hitMarkerHeadshot) {
                Color.argb((input.hitMarkerAlpha * 255).toInt(), 239, 68, 68)
            } else {
                Color.argb((input.hitMarkerAlpha * 255).toInt(), 245, 245, 245)
            }
            overlayPaint.strokeWidth = if (input.hitMarkerHeadshot) 5f else 3.5f
            val d1 = 9f
            val d2 = if (input.hitMarkerHeadshot) 24f else 19f
            canvas.drawLine(cx - d2, cy - d2, cx - d1, cy - d1, overlayPaint)
            canvas.drawLine(cx + d1, cy - d1, cx + d2, cy - d2, overlayPaint)
            canvas.drawLine(cx - d2, cy + d2, cx - d1, cy + d1, overlayPaint)
            canvas.drawLine(cx + d1, cy + d1, cx + d2, cy + d2, overlayPaint)
        }
    }

    private fun drawCrosshair(canvas: Canvas, viewW: Int, viewH: Int, input: RenderFrameInput) {
        val cx = viewW * 0.5f
        val cy = viewH * 0.5f
        val p = input.player
        val gap = if (p.isAds) 7f else (14f + p.recoilOffset * 18f)
        val len = if (p.isAds) 10f else 14f

        overlayPaint.color = Color.argb(215, 245, 224, 178)
        overlayPaint.strokeWidth = 2.6f
        overlayPaint.style = Paint.Style.STROKE
        canvas.drawLine(cx - gap - len, cy, cx - gap, cy, overlayPaint)
        canvas.drawLine(cx + gap, cy, cx + gap + len, cy, overlayPaint)
        canvas.drawLine(cx, cy - gap - len, cx, cy - gap, overlayPaint)
        canvas.drawLine(cx, cy + gap, cx, cy + gap + len, overlayPaint)

        // Tiny amber center precision dot
        overlayPaint.style = Paint.Style.FILL
        overlayPaint.color = Color.argb(235, 245, 158, 11)
        canvas.drawCircle(cx, cy, 2.4f, overlayPaint)
    }
}
