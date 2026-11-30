package com.mobcoding.zerobreakout

import kotlin.random.Random

internal const val WAVE_SECONDS = 35
internal const val DEFENSE_SPAWN_DEPTH = 88f

internal enum class DefenseEnemy(val speed: Float, val radius: Float, val leaks: Int) {
    SCOUT(10f, .096f, 1),
    RUNNER(13f, .09f, 1),
    ARMORED(6.5f, .13f, 1),
    ELITE(5.6f, .20f, 2),
    BOSS(1.7f, .32f, 8),
}

internal data class DefenseSpawn(val second: Int, val enemy: DefenseEnemy, val lane: Float, val hp: Int)
internal data class DefenseCardSpawn(val second: Int, val lane: Float, val upgrade: DefenseUpgrade, val hp: Int)
internal data class DefenseWave(val enemies: List<DefenseSpawn>, val cards: List<DefenseCardSpawn> = emptyList())

internal enum class DefenseUpgrade(val title: String, val detail: String) {
    DAMAGE("单发伤害 +1", "每颗子弹额外造成 1 点伤害"),
    RATE("攻速 +1", "每秒额外发射一整轮子弹"),
    RANGE("射程 +4", "更早命中靠近的敌人"),
    PIERCE("穿透 +1", "每颗子弹可额外命中一个目标"),
    BURN("灼伤 +1", "每半秒持续扣血，连射可续时"),
    ARMOR("破甲 +1", "后续直击追加破甲伤害"),
    DRONE("无人机 +1", "多一架无人机，多一条弹道"),
    REPAIR("防线修复 +2", "恢复两颗心，最多八颗"),
    PET("侦察犬", "每 3 秒可为下一次命中标记破甲"),
}

internal fun defenseWaves(seed: Int): List<DefenseWave> {
    val random = Random(seed)
    val lanes = listOf(-.62f, -.31f, 0f, .31f, .62f)
    val cardPool = listOf(DefenseUpgrade.DAMAGE, DefenseUpgrade.RATE, DefenseUpgrade.RANGE,
        DefenseUpgrade.PIERCE, DefenseUpgrade.BURN, DefenseUpgrade.ARMOR)
    return List(8) { wave ->
        val enemies = mutableListOf<DefenseSpawn>()
        if (wave == 0) {
            enemies += DefenseSpawn(0, DefenseEnemy.SCOUT, 0f, 2)
            enemies += DefenseSpawn(2, DefenseEnemy.SCOUT, 0f, 2)
        }
        val eliteLane = if (wave == 0) 0f else lanes.random(random)
        val groupStarts = if (wave == 0) listOf(5, 11, 16, 26) else listOf(1, 7, 14, 19, 25)
        for (start in groupStarts) {
            val lane = lanes.random(random)
            val kind = when {
                wave >= 2 && random.nextInt(4) == 0 -> DefenseEnemy.ARMORED
                wave > 0 && random.nextBoolean() -> DefenseEnemy.RUNNER
                else -> DefenseEnemy.SCOUT
            }
            val count = 2 + wave / 2
            val hp = (2 + wave * 2) * if (kind == DefenseEnemy.ARMORED) 2 else 1
            val formation = if (wave >= 2) random.nextInt(3) else 0
            for (index in 0 until count) {
                val targetLane = if (formation == 1 && index % 2 == 1) (if (lane >= 0f) -.62f else .62f) else lane
                enemies += DefenseSpawn(start + index, kind, targetLane + random.nextInt(-1, 2) * .035f, hp)
                if (formation == 2 && index < 1 + wave / 2) {
                    val flank = if (lane > 0f) lane - .32f else lane + .32f
                    enemies += DefenseSpawn(start + index, kind, flank, hp)
                }
            }
        }
        if (wave < 7) {
            enemies += DefenseSpawn(20, DefenseEnemy.ELITE, eliteLane, 9 + wave * 10)
        } else {
            enemies += DefenseSpawn(0, DefenseEnemy.BOSS, 0f, 950)
        }
        val side = if (random.nextBoolean()) -.48f else .48f
        val cards = if (wave == 0) {
            listOf(DefenseCardSpawn(3, 0f, DefenseUpgrade.DAMAGE, 3),
                DefenseCardSpawn(14, side, cardPool.random(random), 4))
        } else {
            val primary = if (wave == 2 || wave == 4 || wave == 6) DefenseUpgrade.DRONE else cardPool.random(random)
            listOf(DefenseCardSpawn(4, side, primary, 4 + wave),
                DefenseCardSpawn(21, -side, cardPool.random(random), 4 + wave))
        }
        DefenseWave(enemies.sortedBy { it.second }, cards)
    }
}
