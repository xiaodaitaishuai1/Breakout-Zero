package com.mobcoding.zerobreakout

internal const val TICKS_PER_SECOND = 120
internal const val BASE_RANGE = 47f
internal const val BULLET_SPEED = 80f
private const val BURN_INTERVAL = TICKS_PER_SECOND / 2
private const val BURN_DURATION = TICKS_PER_SECOND * 2
internal const val ARMOR_DURATION = TICKS_PER_SECOND * 3

internal fun droneLane(center: Float, index: Int, count: Int): Float {
    val halfWidth = (count - 1) * .045f
    val limit = 1.06f - halfWidth
    return center.coerceIn(-limit, limit) + index * .09f - halfWidth
}

class Bullet internal constructor(
    val startAt: Float,
    val lane: Float,
    internal val aimLane: Float,
    val damage: Int,
    val range: Float,
    internal val burn: Int,
    internal val armor: Int,
    pierce: Int,
    private val laneSlope: Float = 0f,
) {
    var position = startAt
        private set
    internal var hitsRemaining = pierce + 1
        private set
    internal val reachedLimit: Boolean get() = position >= startAt + range

    internal fun laneAt(depth: Float): Float = lane + (depth - startAt) * laneSlope

    internal fun advance() {
        position = minOf(startAt + range, position + BULLET_SPEED / TICKS_PER_SECOND)
    }

    internal fun hit() {
        hitsRemaining--
    }
}

class CombatTarget internal constructor(maxHp: Int, private val unitsPerPoint: Int = 1) {
    var hp = maxHp
        private set
    private var burnStrength = 0
    private var burnUntil = 0
    private var nextBurn = 0
    // A weaker mark can outlast stronger armor without extending the stronger level.
    private val armorUntil = IntArray(GateStat.ARMOR.maximum + 1)

    fun burnLevel(tick: Int): Int = if (tick <= burnUntil) burnStrength else 0

    fun armorLevel(tick: Int): Int {
        for (level in armorUntil.lastIndex downTo 1) {
            if (tick < armorUntil[level]) return level
        }
        return 0
    }

    internal fun hit(bullet: Bullet, tick: Int, petMark: Boolean) {
        takeDamage(bullet.damage, armorLevel(tick) * unitsPerPoint)
        if (hp == 0) return
        if (bullet.burn > 0) applyBurn(bullet.burn, tick)
        if (bullet.armor > 0) armorUntil[bullet.armor] = tick + ARMOR_DURATION
        if (petMark) armorUntil[1] = tick + ARMOR_DURATION
    }

    internal fun takeDamage(damage: Int, bonus: Int = 0) {
        hp = (hp.toLong() - damage - bonus).coerceAtLeast(0).toInt()
    }

    private fun applyBurn(level: Int, tick: Int) {
        if (burnLevel(tick) == 0) {
            nextBurn = tick + BURN_INTERVAL
            burnStrength = level
        } else {
            burnStrength = maxOf(burnStrength, level)
        }
        burnUntil = tick + BURN_DURATION
    }

    internal fun tickBurn(tick: Int): Int {
        if (hp == 0 || tick != nextBurn || tick > burnUntil) return 0
        val damage = minOf(hp, burnStrength * unitsPerPoint)
        hp -= damage
        nextBurn += BURN_INTERVAL
        return damage
    }
}
