package com.mobcoding.zerobreakout

import kotlin.random.Random

internal const val DEFENSE_POINT = 100
internal const val DEFENSE_MAX_HEARTS = 8
private const val MAX_SKILL_LEVEL = 3

internal enum class DefenseGate(val label: String, val cap: Int, val baseRequiredDamage: Int) {
    DAMAGE("伤害", 200, 20),
    DRONE("机器人", 100, 10),
}

internal fun formatDefensePoints(value: Int): String =
    "${value / DEFENSE_POINT}.${(value % DEFENSE_POINT).toString().padStart(2, '0')}"

internal class DefenseGateCharge(val kind: DefenseGate, requiredDamage: Int = kind.baseRequiredDamage) {
    private val maxHp = requiredDamage * DEFENSE_POINT
    private var damageReceived = 0
    val hp: Int get() = maxHp - damageReceived
    val progress: Float get() = damageReceived.toFloat() / maxHp
    val reward: Int get() = damageReceived * kind.cap / maxHp

    fun hit(damage: Int) {
        damageReceived += damage.coerceAtMost(hp)
    }
}

internal enum class DefenseUpgrade(val label: String, val detail: String, val maxRoll: Int, val cap: Int) {
    DAMAGE("单发伤害", "提高每颗子弹的伤害", 3, Int.MAX_VALUE),
    RATE("攻速", "提高全队每秒射击轮数", 2, 12),
    PIERCE("穿透", "子弹可穿过更多敌人", 2, 6),
    BURN("灼伤", "每半秒造成伤害，连射可续时", 2, GateStat.BURN.maximum),
    ARMOR("破甲", "后续直击追加破甲伤害", 2, GateStat.ARMOR.maximum),
    LIGHTNING("连锁闪电", "电击附近敌人，升级增加跳跃与伤害", 2, MAX_SKILL_LEVEL),
    ICE("冰冻弹", "直击后减速 1 秒，升级提高减速", 2, MAX_SKILL_LEVEL),
    SHOCKWAVE("震荡波", "直击击杀时溅射，间隔 1 秒", 2, MAX_SKILL_LEVEL),
    INTERCEPT("拦截护盾", "抵挡远程弹，升级缩短充能", 2, MAX_SKILL_LEVEL),
    DRONE("机器人", "增加出战机器人和弹道", 2, 6),
    REPAIR("防线修复", "恢复防线生命", 2, DEFENSE_MAX_HEARTS),
    PET("侦察犬", "每 3 秒可为下一次命中标记破甲", 1, 1),
}

internal data class DefenseReward(val upgrade: DefenseUpgrade, val amount: Int) {
    val title: String get() = if (upgrade == DefenseUpgrade.PET) upgrade.label else "${upgrade.label} +$amount"
}

internal class DefenseBuild {
    private val levels = IntArray(DefenseUpgrade.entries.size).apply {
        this[DefenseUpgrade.RATE.ordinal] = 5
        this[DefenseUpgrade.REPAIR.ordinal] = DEFENSE_MAX_HEARTS
    }
    private var droneCredit = DEFENSE_POINT
    var damage = DEFENSE_POINT
        private set
    val squad: Int get() = droneCredit / DEFENSE_POINT
    val hearts: Int get() = level(DefenseUpgrade.REPAIR)

    fun level(upgrade: DefenseUpgrade): Int = levels[upgrade.ordinal]

    fun collectGate(gate: DefenseGate, reward: Int) {
        when (gate) {
            DefenseGate.DAMAGE -> damage += reward
            DefenseGate.DRONE -> droneCredit = (droneCredit + reward).coerceAtMost(DefenseUpgrade.DRONE.cap * DEFENSE_POINT)
        }
    }

    fun loseHearts(amount: Int) {
        levels[DefenseUpgrade.REPAIR.ordinal] = (hearts - amount).coerceAtLeast(0)
    }

    fun offer(random: Random): List<DefenseReward> {
        val pool = DefenseUpgrade.entries.filter { maxIncrease(it) > 0 }.shuffled(random)
        val growth = if (squad == 1 && level(DefenseUpgrade.PIERCE) == 0) {
            pool.first { it == DefenseUpgrade.DRONE || it == DefenseUpgrade.PIERCE }
        } else null
        val options = if (growth == null || growth in pool.take(3)) pool.take(3)
            else (pool.take(2) + growth).shuffled(random)
        return options.map { upgrade ->
            DefenseReward(upgrade, random.nextInt(1, maxIncrease(upgrade) + 1))
        }
    }

    fun apply(reward: DefenseReward) {
        val (upgrade, amount) = reward
        require(amount in 1..maxIncrease(upgrade))
        when (upgrade) {
            DefenseUpgrade.DAMAGE -> collectGate(DefenseGate.DAMAGE, amount * DEFENSE_POINT)
            DefenseUpgrade.DRONE -> collectGate(DefenseGate.DRONE, amount * DEFENSE_POINT)
            else -> levels[upgrade.ordinal] += amount
        }
    }

    private fun maxIncrease(upgrade: DefenseUpgrade): Int {
        val current = when (upgrade) {
            DefenseUpgrade.DRONE -> squad
            else -> level(upgrade)
        }
        return minOf(upgrade.maxRoll, upgrade.cap - current)
    }
}
