package com.mobcoding.zerobreakout

import kotlin.random.Random

internal const val WAVE_SECONDS = 20
internal const val DEFENSE_SECONDS = 180
internal const val DEFENSE_SPAWN_DEPTH = 88f
internal const val DEFENSE_LANE_SCALE = 164f
internal const val MAX_LIGHTNING_LEVEL = 3

internal enum class DefenseEnemy(val speed: Float, val radius: Float, val leaks: Int) {
    SCOUT(10f, .096f, 1),
    RUNNER(13f, .09f, 1),
    ARMORED(6.5f, .13f, 1),
    SHOOTER(7.5f, .12f, 1),
    ELITE(5.6f, .20f, 2),
    BOSS(1.7f, .32f, 8),
}

internal data class DefenseSpawn(val second: Int, val enemy: DefenseEnemy, val lane: Float, val hp: Int)
internal data class DefenseCardSpawn(val second: Int, val lane: Float, val upgrade: DefenseUpgrade, val hp: Int)
internal data class DefenseWave(val enemies: List<DefenseSpawn>, val cards: List<DefenseCardSpawn> = emptyList())

internal enum class DefenseUpgrade(val title: String, val detail: String) {
    DAMAGE("单发伤害 +1", "每颗子弹额外造成 1 点伤害"),
    RATE("攻速 +1", "每秒额外发射一整轮子弹"),
    PIERCE("穿透 +1", "每颗子弹可额外命中一个目标"),
    BURN("灼伤 +1", "每半秒持续扣血，连射可续时"),
    ARMOR("破甲 +1", "后续直击追加破甲伤害"),
    LIGHTNING("连锁闪电 +1", "电击附近敌人，升级增加跳跃次数与伤害"),
    DRONE("无人机 +1", "多一架无人机，多一条弹道"),
    REPAIR("防线修复 +2", "恢复两颗心，最多八颗"),
    PET("侦察犬", "每 3 秒可为下一次命中标记破甲"),
}

internal fun defenseWaves(seed: Int): List<DefenseWave> {
    val random = Random(seed)
    val lanes = listOf(-.62f, -.31f, 0f, .31f, .62f)
    val cardPool = listOf(DefenseUpgrade.DAMAGE, DefenseUpgrade.RATE,
        DefenseUpgrade.PIERCE, DefenseUpgrade.BURN, DefenseUpgrade.ARMOR)
    val batchSizes = listOf(3, 4, 4, 5, 6, 7, 8, 8)
    val scoutHp = listOf(1, 2, 2, 3, 4, 5, 6, 7)
    val shooterBatches = listOf(2, 4, 5)
    return List(8) { wave ->
        val enemies = mutableListOf<DefenseSpawn>()
        val shooters = if (wave == 0) 0 else minOf(3, (wave + 1) / 2)
        val rangedBatches = shooterBatches.take(shooters)
        val eliteLane = if (wave == 0) 0f else lanes.random(random)
        repeat(6) { batch ->
            val opening = wave == 0 && batch < 2
            val lane = if (opening) 0f else lanes.random(random)
            val flank = if (lane > 0f) lane - .31f else lane + .31f
            val split = wave >= 2 && (batch % 2 == 1 || wave >= 5)
            repeat(batchSizes[wave]) { index ->
                val kind = when {
                    index == 0 && batch in rangedBatches -> DefenseEnemy.SHOOTER
                    wave >= 2 && index == batchSizes[wave] - 1 && batch % 2 == 1 -> DefenseEnemy.ARMORED
                    wave > 0 && index % 3 == 1 -> DefenseEnemy.RUNNER
                    else -> DefenseEnemy.SCOUT
                }
                val targetLane = if (split && index % 2 == 1) flank else lane
                val jitter = if (opening) 0f else random.nextInt(-1, 2) * .055f
                val hp = when (kind) {
                    DefenseEnemy.ARMORED -> scoutHp[wave] * 2
                    DefenseEnemy.SHOOTER -> scoutHp[wave] + 2
                    else -> scoutHp[wave] + if (wave == 0 && batch >= 2) 1 else 0
                }
                val offset = if (opening) index else index * 3 / batchSizes[wave]
                enemies += DefenseSpawn(batch * 3 + offset, kind, targetLane + jitter, hp)
            }
        }
        if (wave < 7) {
            enemies += DefenseSpawn(12, DefenseEnemy.ELITE, eliteLane, 7 + wave * 6)
        } else {
            enemies += DefenseSpawn(0, DefenseEnemy.BOSS, 0f, 3600)
        }
        val side = if (random.nextBoolean()) -.48f else .48f
        val primary = when (wave) {
            0 -> DefenseUpgrade.DAMAGE
            1, 3, 5 -> DefenseUpgrade.LIGHTNING
            2, 4, 6 -> DefenseUpgrade.DRONE
            else -> cardPool.random(random)
        }
        val cards = listOf(
            DefenseCardSpawn(3, if (wave == 0) 0f else side, primary, 3 + wave),
            DefenseCardSpawn(10, -side, cardPool.random(random), 4 + wave),
        )
        DefenseWave(enemies.sortedBy { it.second }, cards)
    }
}
