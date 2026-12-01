package com.mobcoding.zerobreakout

import kotlin.math.roundToInt
import kotlin.random.Random

internal const val WAVE_SECONDS = 20
internal const val DEFENSE_SECONDS = 180
internal const val DEFENSE_SPAWN_DEPTH = 88f
internal const val DEFENSE_LANE_SCALE = 164f
internal const val DEFENSE_DEFAULT_DENSITY = 200
internal const val DEFENSE_MIN_DENSITY = 100
internal const val DEFENSE_MAX_DENSITY = 400
internal const val DEFENSE_DENSITY_STEP = 25

internal fun defenseDensity(value: Int): Int =
    ((value.coerceIn(DEFENSE_MIN_DENSITY, DEFENSE_MAX_DENSITY) + DEFENSE_DENSITY_STEP / 2) /
        DEFENSE_DENSITY_STEP) * DEFENSE_DENSITY_STEP

internal enum class DefenseStage(val title: String, val detail: String, val bossHp: Int) {
    OUTPOST("边境哨站", "密集小怪沿主路推进", 1100),
    JUNCTION("交叉防线", "左右两路轮流夹击", 1300),
    FOUNDRY("装甲工厂", "装甲敌人混入怪群", 1500);

    fun unlockAfterWin(highestUnlocked: Int): Int =
        maxOf(highestUnlocked, (ordinal + 1).coerceAtMost(entries.lastIndex))
}

internal enum class DefenseEnemy(val speed: Float, val radius: Float, val leaks: Int) {
    SCOUT(10f, .096f, 1),
    RUNNER(13f, .09f, 1),
    ARMORED(6.5f, .13f, 1),
    SHOOTER(7.5f, .12f, 1),
    ELITE(5.6f, .20f, 2),
    MINIBOSS(3.3f, .24f, 2),
    BOSS(1.7f, .32f, 8);

    val commander: Boolean get() = this == ELITE || this == MINIBOSS || this == BOSS
}

internal data class DefenseSpawn(
    val second: Int,
    val enemy: DefenseEnemy,
    val lane: Float,
    val hp: Int,
    val offsetTicks: Int = 0,
) {
    val atTick: Int get() = second * TICKS_PER_SECOND + offsetTicks
}

internal data class DefenseGateSpawn(val second: Int, val lane: Float, val gate: DefenseGate)
internal data class DefenseWave(val enemies: List<DefenseSpawn>, val gates: List<DefenseGateSpawn> = emptyList())

internal fun defenseWaves(seed: Int, stage: DefenseStage, density: Int): List<DefenseWave> {
    val random = Random(seed xor (stage.ordinal * 45293))
    val formationRandom = Random(seed xor (stage.ordinal * 81463) xor 32633)
    val lanes = listOf(-.58f, -.29f, 0f, .29f, .58f)
    val waveCounts = listOf(18, 24, 24, 30, 36, 42, 48, 48)
    val scoutHp = listOf(1, 1, 1, 2, 2, 3, 3, 4)
    val waveTicks = 3 * TICKS_PER_SECOND
    return List(8) { wave ->
        val count = (waveCounts[wave] * defenseDensity(density) / 100f).roundToInt()
        val enemies = mutableListOf<DefenseSpawn>()
        val firstSide = if (random.nextBoolean()) -.44f else .44f
        val gateSide = if (wave == 0) 0f else firstSide
        val junctionSide = firstSide * if (wave < 3) .55f else .80f
        repeat(6) { batch ->
            val opening = wave == 0 && batch < 3
            val center = when {
                opening -> 0f
                stage == DefenseStage.JUNCTION -> if (batch % 2 == 0) junctionSide else -junctionSide
                else -> lanes.random(random)
            }
            val flank = if (center >= 0f) center - .29f else center + .29f
            val groupSize = count * (batch + 1) / 6 - count * batch / 6
            val tracks = listOf(-.15f, 0f, .15f).shuffled(formationRandom)
            val spacing = waveTicks / groupSize
            repeat(groupSize) { index ->
                val kind = when {
                    wave > 0 && index == 0 && batch in 2..4 && batch < 3 + wave / 2 -> DefenseEnemy.SHOOTER
                    wave >= 2 && stage == DefenseStage.FOUNDRY && index % 4 == 3 -> DefenseEnemy.ARMORED
                    wave >= 3 && batch % 2 == 1 && index == groupSize - 1 -> DefenseEnemy.ARMORED
                    wave >= 3 && stage == DefenseStage.JUNCTION && index == groupSize / 2 -> DefenseEnemy.RUNNER
                    else -> DefenseEnemy.SCOUT
                }
                val baseLane = when {
                    stage == DefenseStage.JUNCTION -> if (wave >= 2 && batch % 2 == 1 && index >= groupSize * 4 / 5)
                        flank else center
                    stage == DefenseStage.FOUNDRY && !opening && index % 5 == 4 -> flank
                    else -> center
                }
                val lane = baseLane + tracks[index % tracks.size] + formationRandom.nextFloat() * .07f - .035f
                val hp = when (kind) {
                    DefenseEnemy.ARMORED -> scoutHp[wave] + 2
                    DefenseEnemy.SHOOTER -> scoutHp[wave] + 1
                    else -> scoutHp[wave]
                }
                val offset = index * waveTicks / groupSize + formationRandom.nextInt(spacing * 3 / 4 + 1)
                enemies += DefenseSpawn(batch * 3, kind, lane, hp, offset)
            }
        }
        val commanderLane = if (wave <= 2) 0f else firstSide * .65f
        when (wave) {
            1, 3, 5 -> enemies += DefenseSpawn(if (wave == 1) 1 else 6, DefenseEnemy.ELITE,
                commanderLane, if (wave == 1) 8 else 14 + 4 * wave)
            2, 4, 6 -> enemies += DefenseSpawn(7, DefenseEnemy.MINIBOSS, commanderLane, 22 + 9 * wave)
            7 -> enemies += DefenseSpawn(0, DefenseEnemy.BOSS, 0f, stage.bossHp)
        }
        val gates = listOf(
            DefenseGateSpawn(3, gateSide, DefenseGate.DAMAGE),
            DefenseGateSpawn(10, if (wave <= 1) 0f else -gateSide, DefenseGate.DRONE),
        )
        DefenseWave(enemies.sortedBy { it.atTick }, gates)
    }
}
