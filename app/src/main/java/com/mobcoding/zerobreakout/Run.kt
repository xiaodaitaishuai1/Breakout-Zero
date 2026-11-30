package com.mobcoding.zerobreakout

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val BOSS_RANGE = 47f
private const val BLOCK_RANGE = 42f

enum class PlayMode(
    val storageId: String,
    val label: String,
    val blockHitRadius: Float,
    val bossHitRadius: Float,
) {
    PURE("pure", "纯爽", .42f, .46f),
    NORMAL("normal", "正常", .34f, .32f),
    HARD("hard", "困难", .25f, .16f),
}

enum class GateOp { ADD, MULTIPLY, SUBTRACT }
enum class GateStat(val label: String, val maximum: Int) {
    SQUAD("人数", 999),
    DAMAGE("伤害", Int.MAX_VALUE - 500),
    FIRE_RATE("攻速", 12),
    RANGE("射程", 16),
    SHIELD("护盾", 3),
    PROJECTILES("弹道", 3),
}
sealed interface Item
data class Gate(val operation: GateOp, val value: Int, val stat: GateStat = GateStat.SQUAD) : Item {
    init {
        require(value > 0)
        require(stat == GateStat.SQUAD || operation == GateOp.ADD)
    }

    fun apply(current: Int): Int = when (operation) {
        GateOp.ADD -> current.toLong() + value
        GateOp.MULTIPLY -> current.toLong() * value
        GateOp.SUBTRACT -> current.toLong() - value
    }.coerceIn(0L, stat.maximum.toLong()).toInt()
    val label: String get() = when (operation) {
        GateOp.ADD -> "+$value"
        GateOp.MULTIPLY -> "×$value"
        GateOp.SUBTRACT -> "−$value"
    }
}
data class Block(val hp: Int, val reward: Int) : Item
data class Hazard(val loss: Int) : Item
data class Obstacle(val lane: Float, val item: Item)
data class Spawn(val at: Float, val items: List<Obstacle>)
data class Stage(val name: String, val description: String, val length: Float, val speed: Float,
                 val rows: List<Spawn>, val bossHealth: Int,
                 val pureBossHealth: Int = bossHealth, val hardBossHealth: Int = bossHealth)
enum class Phase { RUNNING, PAUSED, WON, LOST }
enum class EffectKind { BOOST, DAMAGE, BREAK, SHOT, UPGRADE, SHIELD }
data class Effect(
    val kind: EffectKind, val lane: Float, val at: Float, val amount: Int, val birth: Float,
    val stat: GateStat? = null, val shotFrom: Float = 0f,
)
class Target(val data: Obstacle) {
    var hp = (data.item as? Block)?.hp ?: 0
    var cleared = false
}
class TrackRow(val at: Float, val targets: List<Target>)

class Run(val stage: Stage, val mode: PlayMode = PlayMode.NORMAL) {
    val rows = stage.rows.map { TrackRow(it.at, it.items.map(::Target)) }
    val effects = mutableListOf<Effect>()
    var phase = Phase.RUNNING
        private set
    var squad = 1
        private set
    private var damageBonus = 0
    val damage: Int get() = (squad + 1) / 2 + damageBonus
    var fireRate = 5
        private set
    var rangeBonus = 0
        private set
    var shields = 0
        private set
    var projectiles = 1
        private set
    var lane = 0f
        private set
    var distance = 0f
        private set
    var time = 0f
        private set
    var destroyed = 0
        private set
    val bossMaxHp = when (mode) {
        PlayMode.PURE -> stage.pureBossHealth
        PlayMode.NORMAL -> stage.bossHealth
        PlayMode.HARD -> stage.hardBossHealth
    }
    var bossHp = bossMaxHp
        private set
    val bossAt = stage.length + 52f
    val bossApproachAt: Float get() = bossAt - BOSS_RANGE - rangeBonus - 15f
    val bossAligned: Boolean get() = abs(lane) <= mode.bossHitRadius
    private var nextRow = 0
    private var fireProgress = 0.0
    private var targetLane = 0f

    fun steer(to: Float) { targetLane = to.coerceIn(-.91f, .91f) }
    fun pause() { if (phase == Phase.RUNNING) phase = Phase.PAUSED }
    fun resume() { if (phase == Phase.PAUSED) phase = Phase.RUNNING }

    fun step(seconds: Float) {
        if (phase != Phase.RUNNING || seconds <= 0f) return
        val dt = min(seconds, .05f)
        time += dt
        lane += (targetLane - lane) * min(1f, dt * 17)
        distance += stage.speed * dt
        effects.removeAll { time - it.birth > .9f }
        fireProgress += dt.toDouble() * fireRate
        if (fireProgress >= 1.0) {
            fireProgress -= 1.0
            // Locate the shot within this frame so the range and contact checks use its distance.
            val shotDistance = distance - (fireProgress / fireRate * stage.speed).toFloat()
            fireVolley(shotDistance)
            if (phase == Phase.WON) return
        }
        while (nextRow < rows.size && rows[nextRow].at <= distance) {
            cross(rows[nextRow++])
            if (phase == Phase.LOST) return
        }
        if (phase == Phase.RUNNING && distance >= bossAt) {
            squad = 0
            phase = Phase.LOST
        }
    }

    private fun cross(row: TrackRow) {
        val target = row.targets.filterNot { it.cleared }.minByOrNull { abs(it.data.lane - lane) } ?: return
        if (abs(target.data.lane - lane) > .49f) return
        val loss = when (val item = target.data.item) {
            is Gate -> {
                applyGate(item, target.data.lane)
                return
            }
            is Block -> max(2, (target.hp + 3) / 4)
            is Hazard -> item.loss
        }
        if (shields > 0) {
            shields--
            emit(EffectKind.SHIELD, target.data.lane, distance, -1, GateStat.SHIELD)
            return
        }
        val lost = min(squad, loss)
        squad -= lost
        if (lost > 0) emit(EffectKind.DAMAGE, target.data.lane, distance, -lost)
        if (squad == 0) phase = Phase.LOST
    }

    private fun applyGate(gate: Gate, gateLane: Float) {
        val current = when (gate.stat) {
            GateStat.SQUAD -> squad
            GateStat.DAMAGE -> damageBonus
            GateStat.FIRE_RATE -> fireRate
            GateStat.RANGE -> rangeBonus
            GateStat.SHIELD -> shields
            GateStat.PROJECTILES -> projectiles
        }
        val next = gate.apply(current)
        if (next == current) return
        val kind = when (gate.stat) {
            GateStat.SQUAD -> {
                squad = next
                if (squad == 0) phase = Phase.LOST
                if (next < current) EffectKind.DAMAGE else EffectKind.BOOST
            }
            GateStat.DAMAGE -> { damageBonus = next; EffectKind.UPGRADE }
            GateStat.FIRE_RATE -> { fireRate = next; EffectKind.UPGRADE }
            GateStat.RANGE -> { rangeBonus = next; EffectKind.UPGRADE }
            GateStat.SHIELD -> { shields = next; EffectKind.UPGRADE }
            GateStat.PROJECTILES -> { projectiles = next; EffectKind.UPGRADE }
        }
        emit(kind, gateLane, distance, next - current, gate.stat)
    }

    private fun fireVolley(shotDistance: Float) {
        val shotDamage = damage
        for (index in nextRow until rows.size) {
            val row = rows[index]
            if (row.at - shotDistance > BLOCK_RANGE + rangeBonus) break
            if (row.at < shotDistance) continue
            val crates = row.targets.filter { it.data.item is Block && !it.cleared }
            val primary = crates
                .minByOrNull { abs(it.data.lane - lane) } ?: continue
            if (abs(primary.data.lane - lane) > mode.blockHitRadius) continue
            val secondary = crates.firstOrNull { it !== primary }
            repeat(projectiles) { shot ->
                val target = when {
                    shot > 0 && secondary != null && !secondary.cleared -> secondary
                    !primary.cleared -> primary
                    else -> null
                } ?: return
                emitShot(target.data.lane, row.at, shot)
                hitCrate(target, row.at, shotDamage)
            }
            return
        }
        if (bossAt - shotDistance !in 0f..(BOSS_RANGE + rangeBonus) || !bossAligned) return
        repeat(projectiles) { shot ->
            emitShot(0f, bossAt, shot)
            bossHp = max(0, bossHp - shotDamage)
        }
        if (bossHp == 0) phase = Phase.WON
    }

    private fun hitCrate(target: Target, at: Float, shotDamage: Int) {
        target.hp = max(0, target.hp - shotDamage)
        if (target.hp > 0) return

        target.cleared = true
        destroyed++
        val reward = (target.data.item as Block).reward
        val granted = min(GateStat.SQUAD.maximum - squad, reward)
        squad += granted
        emit(EffectKind.BREAK, target.data.lane, at, granted)
    }

    private fun emitShot(targetLane: Float, at: Float, shot: Int) {
        val offset = when (shot) {
            1 -> -.065f
            2 -> .065f
            else -> 0f
        }
        effects.add(Effect(EffectKind.SHOT, targetLane, at, 0, time, shotFrom = lane + offset))
    }

    private fun emit(kind: EffectKind, x: Float, at: Float, amount: Int, stat: GateStat? = null) {
        effects.add(Effect(kind, x, at, amount, time, stat))
    }
}
