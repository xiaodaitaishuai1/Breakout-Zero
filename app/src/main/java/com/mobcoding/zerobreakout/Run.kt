package com.mobcoding.zerobreakout

import kotlin.math.abs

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

enum class GateStat(val label: String, val maximum: Int) {
    SQUAD("人数", 6),
    DAMAGE("单发伤害", Int.MAX_VALUE),
    FIRE_RATE("攻速", 12),
    RANGE("射程", 16),
    SHIELD("护盾", 3),
    PIERCE("穿透", 2),
    BURN("灼伤", 3),
    ARMOR("破甲", 3),
}

sealed interface Item
data class Gate(val value: Int, val stat: GateStat = GateStat.SQUAD) : Item {
    init {
        require(if (stat == GateStat.SQUAD) value == 1 || value < 0 else value > 0)
    }

    fun apply(current: Int): Int =
        (current.toLong() + value).coerceIn(0L, stat.maximum.toLong()).toInt()

    val label: String get() = if (value > 0) "+$value" else "−${-value.toLong()}"
}

sealed interface Shootable : Item { val hp: Int }
data class Block(override val hp: Int, val reinforces: Boolean = false) : Shootable
data class RescuePod(override val hp: Int) : Shootable
data class Hazard(val loss: Int) : Item
data class Obstacle(val lane: Float, val item: Item)
data class Spawn(val at: Float, val items: List<Obstacle>)
data class Stage(
    val name: String, val description: String, val length: Float, val speed: Float,
    val rows: List<Spawn>, val bossHealth: Int,
    val pureBossHealth: Int = bossHealth, val hardBossHealth: Int = bossHealth,
)

enum class Phase { RUNNING, PAUSED, WON, LOST }
enum class EffectKind { BOOST, DAMAGE, BREAK, UPGRADE, SHIELD, HIT, BURN, RESCUE, PET_MARK }
data class Effect(
    val kind: EffectKind, val lane: Float, val at: Float, val amount: Int, val birth: Float,
    val stat: GateStat? = null,
)

class Target(val data: Obstacle) {
    val combat = (data.item as? Shootable)?.let { CombatTarget(it.hp) }
    val hp: Int get() = combat?.hp ?: 0
    val cleared: Boolean get() = combat?.hp == 0
}
class TrackRow(val at: Float, val targets: List<Target>)

class Run(val stage: Stage, val mode: PlayMode = PlayMode.NORMAL) {
    val rows = stage.rows.sortedBy { it.at }.map { TrackRow(it.at, it.items.map(::Target)) }
    private val activeBullets = mutableListOf<Bullet>()
    val bullets: List<Bullet> get() = activeBullets
    private val activeEffects = ArrayList<Effect>()
    val effects: List<Effect> get() = activeEffects
    var phase = Phase.RUNNING
        private set
    var squad = 1
        private set
    var damage = 1
        private set
    var fireRate = 5
        private set
    var rangeBonus = 0
        private set
    var shields = 0
        private set
    var pierce = 0
        private set
    var burn = 0
        private set
    var armor = 0
        private set
    var hasPet = false
        private set
    var petLane = 0f
        private set
    var lane = 0f
        private set
    var tick = 0
        private set
    val time: Float get() = tick.toFloat() / TICKS_PER_SECOND
    val distance: Float get() = tick * stage.speed / TICKS_PER_SECOND
    var destroyed = 0
        private set

    val bossMaxHp = when (mode) {
        PlayMode.PURE -> stage.pureBossHealth
        PlayMode.NORMAL -> stage.bossHealth
        PlayMode.HARD -> stage.hardBossHealth
    }
    val boss = CombatTarget(bossMaxHp)
    val bossHp: Int get() = boss.hp
    val bossAt = stage.length + 52f
    val bossApproachAt: Float get() = bossAt - BASE_RANGE - rangeBonus - 15f
    val bossAligned: Boolean get() = abs(lane) <= mode.bossHitRadius

    private var petReadyAt = 0
    private var nextRow = 0
    private var volleyProgress = 0
    private var pendingTicks = 0.0
    private var targetLane = 0f

    fun steer(to: Float) { targetLane = to.coerceIn(-.91f, .91f) }
    fun pause() { if (phase == Phase.RUNNING) phase = Phase.PAUSED }
    fun resume() { if (phase == Phase.PAUSED) phase = Phase.RUNNING }

    fun step(seconds: Float) {
        if (phase != Phase.RUNNING || seconds <= 0f || !seconds.isFinite()) return
        pendingTicks += minOf(seconds, .05f).toDouble() * TICKS_PER_SECOND
        while (pendingTicks >= 1.0 && phase == Phase.RUNNING) {
            pendingTicks--
            advanceTick()
        }
    }

    private fun advanceTick() {
        tick++
        lane += (targetLane - lane) * (17f / TICKS_PER_SECOND)
        if (hasPet) petLane += (lane - petLane) * (8f / TICKS_PER_SECOND)
        activeEffects.removeAll { time - it.birth > .9f }

        advanceBurn()
        if (phase != Phase.RUNNING) return
        advanceBullets()
        if (phase != Phase.RUNNING) return

        val rateBeforeCrossing = fireRate
        while (nextRow < rows.size && rows[nextRow].at <= distance) {
            cross(rows[nextRow++])
            if (phase == Phase.LOST) return
        }
        if (distance >= bossAt) {
            squad = 0
            phase = Phase.LOST
            return
        }
        volleyProgress += rateBeforeCrossing
        if (volleyProgress >= TICKS_PER_SECOND) {
            volleyProgress -= TICKS_PER_SECOND
            fireVolley()
        }
    }

    private fun cross(row: TrackRow) {
        val target = row.targets.minByOrNull { abs(it.data.lane - lane) } ?: return
        val targetLane = target.data.lane
        if (target.cleared || abs(targetLane - lane) > .49f) return
        val collisionLoss = when (val item = target.data.item) {
            is Gate -> {
                applyGate(item, targetLane)
                return
            }
            is Shootable -> maxOf(2, (target.hp + 3) / 4)
            is Hazard -> item.loss
        }
        if (shields > 0) {
            shields--
            emit(EffectKind.SHIELD, targetLane, row.at, -1, GateStat.SHIELD)
            return
        }
        val lost = minOf(squad, collisionLoss)
        squad -= lost
        if (lost > 0) emit(EffectKind.DAMAGE, targetLane, row.at, -lost)
        if (squad == 0) phase = Phase.LOST
    }

    private fun applyGate(gate: Gate, gateLane: Float) {
        val current = when (gate.stat) {
            GateStat.SQUAD -> squad
            GateStat.DAMAGE -> damage
            GateStat.FIRE_RATE -> fireRate
            GateStat.RANGE -> rangeBonus
            GateStat.SHIELD -> shields
            GateStat.PIERCE -> pierce
            GateStat.BURN -> burn
            GateStat.ARMOR -> armor
        }
        val next = gate.apply(current)
        if (next == current) return
        when (gate.stat) {
            GateStat.SQUAD -> squad = next
            GateStat.DAMAGE -> damage = next
            GateStat.FIRE_RATE -> fireRate = next
            GateStat.RANGE -> rangeBonus = next
            GateStat.SHIELD -> shields = next
            GateStat.PIERCE -> pierce = next
            GateStat.BURN -> burn = next
            GateStat.ARMOR -> armor = next
        }
        val kind = when {
            gate.stat != GateStat.SQUAD -> EffectKind.UPGRADE
            next < current -> EffectKind.DAMAGE
            else -> EffectKind.BOOST
        }
        emit(kind, gateLane, distance, next - current, gate.stat)
        if (squad == 0) phase = Phase.LOST
    }

    private fun fireVolley() {
        repeat(squad) { index ->
            activeBullets.add(Bullet(distance, droneLane(lane, index, squad), lane, damage,
                BASE_RANGE + rangeBonus, burn, armor, pierce))
        }
    }

    private fun advanceBullets() {
        val iterator = activeBullets.iterator()
        while (iterator.hasNext() && phase == Phase.RUNNING) {
            val bullet = iterator.next()
            val previous = bullet.position
            bullet.advance()
            hitAlongFlight(bullet, previous)
            if (bullet.hitsRemaining == 0 || bullet.reachedLimit) iterator.remove()
        }
    }

    private fun hitAlongFlight(bullet: Bullet, previous: Float) {
        for (index in nextRow until rows.size) {
            val row = rows[index]
            if (row.at > bullet.position || row.at >= bossAt) break
            if (row.at <= previous) continue
            val target = row.targets
                .filter { it.combat != null && !it.cleared }
                .minByOrNull { abs(it.data.lane - bullet.lane) } ?: continue
            val targetLane = target.data.lane
            if (abs(targetLane - bullet.lane) > mode.blockHitRadius) continue
            directHit(target.combat!!, targetLane, row.at, bullet)
            if (target.cleared) destroy(target, row.at)
            if (bullet.hitsRemaining == 0) return
        }
        // Formation offsets are visual lanes. The boss aim corridor tests the center at launch.
        if (bossAt > previous && bossAt <= bullet.position && abs(bullet.aimLane) <= mode.bossHitRadius) {
            directHit(boss, bullet.lane, bossAt, bullet)
            if (bossHp == 0) phase = Phase.WON
        }
    }

    private fun directHit(target: CombatTarget, targetLane: Float, at: Float, bullet: Bullet) {
        val mark = hasPet && tick >= petReadyAt
        if (mark) {
            petReadyAt = tick + ARMOR_DURATION
            emit(EffectKind.PET_MARK, targetLane, at, 0)
        }
        target.hit(bullet, tick, mark)
        bullet.hit()
        emit(EffectKind.HIT, bullet.lane, at, 0)
    }

    private fun advanceBurn() {
        for (row in rows) {
            if (row.at > distance + BASE_RANGE + GateStat.RANGE.maximum) break
            for (target in row.targets) {
                val damage = target.combat?.tickBurn(tick) ?: continue
                if (damage == 0) continue
                emit(EffectKind.BURN, target.data.lane, row.at, damage)
                if (target.cleared) destroy(target, row.at)
            }
        }
        val bossBurn = boss.tickBurn(tick)
        if (bossBurn > 0) emit(EffectKind.BURN, 0f, bossAt, bossBurn)
        if (bossHp == 0) phase = Phase.WON
    }

    private fun destroy(target: Target, at: Float) {
        destroyed++
        when (val item = target.data.item) {
            is Block -> {
                val grant = if (item.reinforces && squad < GateStat.SQUAD.maximum) 1 else 0
                squad += grant
                emit(EffectKind.BREAK, target.data.lane, at, grant, GateStat.SQUAD)
            }
            is RescuePod -> if (!hasPet) {
                hasPet = true
                petLane = lane
                emit(EffectKind.RESCUE, target.data.lane, at, 0)
            }
            else -> error("Only shootable targets can be destroyed")
        }
    }

    private fun emit(kind: EffectKind, lane: Float, at: Float, amount: Int, stat: GateStat? = null) {
        activeEffects.add(Effect(kind, lane, at, amount, time, stat))
    }
}
