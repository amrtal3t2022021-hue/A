package com.example.game.engine

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates high-detail 64x64 procedural PBR-style textures for every Cold War bunker surface:
 * cracked concrete, rusted steel blast doors, hazard tile, cryo tanks, generator turbines,
 * security terminals, barbed perimeter fencing, timber barricades, and wet cobblestone/concrete floors.
 */
class ProceduralTextures {
    companion object {
        const val TEX_SIZE = 64
    }

    val wallConcrete = IntArray(TEX_SIZE * TEX_SIZE)
    val wallBlastDoor = IntArray(TEX_SIZE * TEX_SIZE)
    val wallLab = IntArray(TEX_SIZE * TEX_SIZE)
    val wallFence = IntArray(TEX_SIZE * TEX_SIZE)
    val wallCryo = IntArray(TEX_SIZE * TEX_SIZE)
    val wallGenerator = IntArray(TEX_SIZE * TEX_SIZE)
    val wallTerminal = IntArray(TEX_SIZE * TEX_SIZE)
    val wallExtraction = IntArray(TEX_SIZE * TEX_SIZE)
    val wallBarricade = IntArray(TEX_SIZE * TEX_SIZE)
    val wallCrate = IntArray(TEX_SIZE * TEX_SIZE)
    val floorIndoor = IntArray(TEX_SIZE * TEX_SIZE)
    val floorCourtyard = IntArray(TEX_SIZE * TEX_SIZE)
    val ceilingIndoor = IntArray(TEX_SIZE * TEX_SIZE)

    init {
        val rng = Random(19791114)
        buildConcrete(wallConcrete, rng)
        buildBlastDoor(wallBlastDoor, rng)
        buildLabTile(wallLab, rng)
        buildFence(wallFence, rng)
        buildCryoTank(wallCryo, rng)
        buildGenerator(wallGenerator, rng)
        buildTerminal(wallTerminal, rng)
        buildExtractionGate(wallExtraction, rng)
        buildBarricade(wallBarricade, rng)
        buildCrate(wallCrate, rng)
        buildFloorIndoor(floorIndoor, rng)
        buildFloorCourtyard(floorCourtyard, rng)
        buildCeilingIndoor(ceilingIndoor, rng)
    }

    fun getWallTexture(tile: Int): IntArray = when (tile) {
        BunkerMap.TILE_DOOR_STEEL -> wallBlastDoor
        BunkerMap.TILE_WALL_LAB -> wallLab
        BunkerMap.TILE_WALL_FENCE -> wallFence
        BunkerMap.TILE_WALL_CRYO -> wallCryo
        BunkerMap.TILE_WALL_GENERATOR -> wallGenerator
        BunkerMap.TILE_WALL_TERMINAL -> wallTerminal
        BunkerMap.TILE_GATE_EXTRACTION -> wallExtraction
        BunkerMap.TILE_WINDOW_BARRICADE -> wallBarricade
        BunkerMap.TILE_CRATE -> wallCrate
        else -> wallConcrete
    }

    private fun rgb(r: Int, g: Int, b: Int): Int {
        val cr = r.coerceIn(0, 255)
        val cg = g.coerceIn(0, 255)
        val cb = b.coerceIn(0, 255)
        return (0xFF shl 24) or (cr shl 16) or (cg shl 8) or cb
    }

    private fun noise(x: Int, y: Int, seed: Int): Float {
        var n = x * 374761393 + y * 668265263 + seed * 1442695041
        n = (n xor (n shr 13)) * 1274126177
        return ((n xor (n shr 16)) and 0xFF) / 255f
    }

    private fun fbm(x: Int, y: Int, seed: Int): Float {
        val n1 = noise(x, y, seed)
        val n2 = noise(x / 2, y / 2, seed + 17)
        val n3 = noise(x / 4, y / 4, seed + 31)
        return n1 * 0.25f + n2 * 0.35f + n3 * 0.40f
    }

    private fun buildConcrete(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 1)
                var base = 68f + n * 42f
                // Horizontal formwork seams
                if (y == 0 || y == 31 || y == 32) base *= 0.58f
                if (x == 0 || (y < 32 && x == 32) || (y >= 32 && x == 48)) base *= 0.65f
                // Vertical moisture streaks
                val drip = fbm(x, y / 4, 9)
                if (drip > 0.68f && y > 6) base *= 0.78f
                // Subtle olive/aged grime near bottom
                val grime = if (y > 46) (y - 46) / 18f else 0f
                var r = (base * 0.94f - grime * 16f).toInt()
                var g = (base * 0.97f - grime * 10f).toInt()
                var b = (base * 0.91f - grime * 18f).toInt()
                // Faded red bunker stripe around mid-lower wall
                if (y in 38..41 && n > 0.28f) {
                    r = (r * 0.55f + 75f).toInt()
                    g = (g * 0.45f).toInt()
                    b = (b * 0.45f).toInt()
                }
                // Cracks
                if (abs((x - 18) * 1.4f - (y - 10)) < 0.75f && y in 10..29) {
                    r -= 28; g -= 28; b -= 26
                }
                buf[y * TEX_SIZE + x] = rgb(r, g, b)
            }
        }
        // Subtle rusted bolts on formwork
        for (bx in listOf(4, 28, 36, 60)) {
            for (by in listOf(4, 28, 36, 60)) {
                buf[by * TEX_SIZE + bx] = rgb(95, 58, 42)
            }
        }
    }

    private fun buildBlastDoor(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 22)
                var r = 64 + (n * 28).toInt()
                var g = 70 + (n * 28).toInt()
                var b = 68 + (n * 26).toInt()

                // Recessed armored door frame
                if (x < 5 || x > 58 || y < 5) {
                    r = 42; g = 46; b = 44
                } else if (abs(x - 32) <= 1) {
                    r = 28; g = 30; b = 29
                }

                // Heavy diagonal amber/black hazard stripe band
                if (y in 44..54 && x in 6..57) {
                    val stripe = ((x + y) / 6) % 2 == 0
                    if (stripe && n > 0.24f) {
                        r = 204; g = 140; b = 18
                    } else {
                        r = 28; g = 28; b = 26
                    }
                }

                // Locking wheel & bar silhouette in center
                val dx = x - 32
                val dy = y - 28
                val dist = kotlin.math.sqrt((dx * dx + dy * dy).toFloat())
                if (dist in 5.5f..8.0f) {
                    r = 148; g = 72; b = 40
                }
                // Rust patches
                if (n > 0.72f) {
                    r += 32; g += 8; b -= 12
                }
                buf[y * TEX_SIZE + x] = rgb(r, g, b)
            }
        }
    }

    private fun buildLabTile(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 33)
                var r = 56 + (n * 30).toInt()
                var g = 76 + (n * 34).toInt()
                var b = 70 + (n * 28).toInt()
                // Clean-room ceramic tile grid
                if (x % 16 == 0 || y % 16 == 0) {
                    r = (r * 0.58f).toInt()
                    g = (g * 0.58f).toInt()
                    b = (b * 0.58f).toInt()
                }
                // Peeling lower damp band
                if (y > 42) {
                    val stain = (y - 42) / 22f
                    r = (r - stain * 18f).toInt()
                    g = (g - stain * 8f).toInt()
                    b = (b - stain * 16f).toInt()
                }
                // Chemical conduit pipe near top
                if (y in 10..13) {
                    r = 110; g = 118; b = 108
                    if (y == 10) { r += 26; g += 26; b += 26 }
                    if (y == 13) { r -= 32; g -= 32; b -= 32 }
                }
                buf[y * TEX_SIZE + x] = rgb(r, g, b)
            }
        }
    }

    private fun buildFence(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 44)
                var r = 52 + (n * 28).toInt()
                var g = 58 + (n * 28).toInt()
                var b = 66 + (n * 32).toInt()
                // Lower concrete barrier
                if (y >= 36) {
                    r = 58 + (n * 34).toInt()
                    g = 62 + (n * 32).toInt()
                    b = 64 + (n * 30).toInt()
                    if (y == 36) { r += 20; g += 20; b += 24 }
                } else {
                    // Upper chain-link & night mist look
                    val mesh = ((x + y) % 6 == 0) || ((x - y + 128) % 6 == 0)
                    if (mesh) {
                        r = 95; g = 104; b = 112
                    } else {
                        r = 22 + (n * 18).toInt()
                        g = 30 + (n * 22).toInt()
                        b = 44 + (n * 26).toInt()
                    }
                    // Barbed wire coils at top
                    if (y in 3..8 && sin(x * 0.45) > 0.45) {
                        r = 148; g = 152; b = 156
                    }
                }
                // Steel posts
                if (x in 0..3 || x in 60..63) {
                    r = 46; g = 48; b = 52
                }
                buf[y * TEX_SIZE + x] = rgb(r, g, b)
            }
        }
    }

    private fun buildCryoTank(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 55)
                if (x < 9 || x > 54 || y < 10 || y > 53) {
                    // Brushed steel housing
                    var v = 54 + (n * 24).toInt()
                    if (x == 9 || x == 54) v = 120
                    buf[y * TEX_SIZE + x] = rgb(v, v + 6, v + 4)
                } else {
                    // Glowing bio-containment fluid
                    val bubble = sin((y * 0.35 + x * 0.18).toDouble()).toFloat() * 0.5f + 0.5f
                    val centerGlow = 1f - abs(x - 32) / 26f
                    val g = (115 + centerGlow * 95 + bubble * 35).toInt()
                    val r = (34 + centerGlow * 55 + bubble * 20).toInt()
                    val b = (40 + centerGlow * 30).toInt()
                    // Dark silhouette suspended inside tank
                    val sil = abs(x - 32) < 6 && y in 18..46
                    if (sil) {
                        buf[y * TEX_SIZE + x] = rgb((r * 0.35f).toInt(), (g * 0.38f).toInt(), (b * 0.35f).toInt())
                    } else {
                        buf[y * TEX_SIZE + x] = rgb(r, g, b)
                    }
                }
            }
        }
    }

    private fun buildGenerator(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 66)
                var r = 72 + (n * 28).toInt()
                var g = 68 + (n * 26).toInt()
                var b = 58 + (n * 22).toInt()
                // Copper coils & cooling fins
                if (x in 8..55 && y in 10..48) {
                    val fin = (y % 5 == 0)
                    if (fin) {
                        r = 32; g = 34; b = 32
                    } else {
                        r = 148 + (n * 25).toInt()
                        g = 96 + (n * 18).toInt()
                        b = 46 + (n * 12).toInt()
                    }
                }
                // Amber voltage gauges
                if (x in 16..24 && y in 18..26) {
                    r = 245; g = 160; b = 22
                }
                if (x in 40..48 && y in 18..26) {
                    r = 132; g = 204; b = 22
                }
                buf[y * TEX_SIZE + x] = rgb(r, g, b)
            }
        }
    }

    private fun buildTerminal(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 77)
                var r = 46 + (n * 22).toInt()
                var g = 52 + (n * 22).toInt()
                var b = 50 + (n * 20).toInt()
                // CRT screen bezel
                if (x in 10..53 && y in 12..38) {
                    val scan = if (y % 2 == 0) 0.85f else 1.0f
                    val textLine = (y in 18..19 || y in 23..24 || y in 28..29) && x in 15..(34 + (y % 14))
                    if (textLine) {
                        r = (140 * scan).toInt(); g = (240 * scan).toInt(); b = (90 * scan).toInt()
                    } else {
                        r = (16 * scan).toInt(); g = (52 * scan).toInt(); b = (32 * scan).toInt()
                    }
                }
                // Keyboard / status LEDs
                if (y in 44..47 && x in 14..50 && x % 6 < 3) {
                    r = 240; g = 155; b = 20
                }
                buf[y * TEX_SIZE + x] = rgb(r, g, b)
            }
        }
    }

    private fun buildExtractionGate(buf: IntArray, rng: Random) {
        buildBlastDoor(buf, rng)
        for (y in 6..14) {
            for (x in 16..48) {
                buf[y * TEX_SIZE + x] = if (x % 4 < 2) rgb(225, 48, 38) else rgb(70, 18, 18)
            }
        }
    }

    private fun buildBarricade(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 88)
                // Dark fog window opening behind boards
                var r = 18 + (n * 14).toInt()
                var g = 24 + (n * 18).toInt()
                var b = 32 + (n * 24).toInt()
                // Concrete outer frame
                if (x < 7 || x > 56 || y < 8 || y > 55) {
                    r = 66 + (n * 28).toInt()
                    g = 68 + (n * 26).toInt()
                    b = 64 + (n * 24).toInt()
                } else {
                    // Horizontal wooden planks
                    val plank = (y in 13..20) || (y in 27..34) || (y in 41..48)
                    if (plank) {
                        val grain = sin((x * 0.25 + y * 0.7).toDouble()).toFloat() * 14f
                        r = (118 + grain + n * 24).toInt()
                        g = (78 + grain * 0.7f + n * 18).toInt()
                        b = (42 + grain * 0.4f + n * 12).toInt()
                    }
                }
                buf[y * TEX_SIZE + x] = rgb(r, g, b)
            }
        }
    }

    private fun buildCrate(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 99)
                var r = 82 + (n * 28).toInt()
                var g = 88 + (n * 26).toInt()
                var b = 62 + (n * 20).toInt()
                val border = x < 6 || x > 57 || y < 6 || y > 57
                val cross = abs(x - y) < 3 || abs((63 - x) - y) < 3
                if (border || cross) {
                    r = (r * 0.72f).toInt()
                    g = (g * 0.72f).toInt()
                    b = (b * 0.72f).toInt()
                }
                buf[y * TEX_SIZE + x] = rgb(r, g, b)
            }
        }
    }

    private fun buildFloorIndoor(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 111)
                var base = 48f + n * 26f
                if (x % 32 == 0 || y % 32 == 0) base *= 0.70f
                // Subtle oil/wet puddle sheen
                val puddle = fbm(x / 2, y / 2, 130)
                var r = (base * 0.94f).toInt()
                var g = (base * 0.98f).toInt()
                var b = (base * 0.96f).toInt()
                if (puddle > 0.72f) {
                    r = (r * 0.78f).toInt()
                    g = (g * 0.85f).toInt()
                    b = (b * 0.98f).toInt()
                }
                buf[y * TEX_SIZE + x] = rgb(r, g, b)
            }
        }
    }

    private fun buildFloorCourtyard(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 222)
                val stoneX = (x + if ((y / 16) % 2 == 0) 0 else 8) % 16
                val stoneY = y % 16
                var base = 42f + n * 30f
                if (stoneX == 0 || stoneY == 0) base *= 0.62f
                val r = (base * 0.86f).toInt()
                val g = (base * 0.92f).toInt()
                val b = (base * 1.06f).toInt()
                buf[y * TEX_SIZE + x] = rgb(r, g, b)
            }
        }
    }

    private fun buildCeilingIndoor(buf: IntArray, rng: Random) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val n = fbm(x, y, 333)
                var v = 34 + (n * 20).toInt()
                if (x % 16 == 0 || y % 32 == 0) v = 22
                buf[y * TEX_SIZE + x] = rgb(v, v + 3, v + 4)
            }
        }
    }
}
