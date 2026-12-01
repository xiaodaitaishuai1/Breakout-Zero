package com.mobcoding.zerobreakout

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

internal const val DEFENSE_MAX_HEARTS = 8
internal const val DEFENSE_WARNING_TICKS = 84
internal const val DEFENSE_EFFECT_TICKS = 24
internal const val DEFENSE_REMOTE_HIT_RADIUS = .13f
private const val DEFENSE_AIM_CORRECTION = 400f * .06f / DEFENSE_LANE_SCALE
private const val DEFENSE_ATTACK_DEPTH = 58f
private const val DEFENSE_ATTACK_COOLDOWN = 4 * TICKS_PER_SECOND
private const val DEFENSE_BOLT_SPEED = 100f
private const val LIGHTNING_COOLDOWN = 42
internal enum class DefensePhase { RUNNING, PAUSED, CHOOSING, WON, LOST, TIMED_OUT }

internal class DefenseTarget(
    val lane: Float,
    val hp: Int,
    val enemy: DefenseEnemy? = null,
    val upgrade: DefenseUpgrade? = null,
) {
    val combat = CombatTarget(hp)
    val radius: Float get() = enemy?.radius ?: .17f
    var x = lane
        private set
    var previousX = x
        private set
    var depth = if (enemy == null) 50f else DEFENSE_SPAWN_DEPTH
        private set
    var previousDepth = depth
        private set
    private var age = 0
    var warning: DefenseWarning? = null
        private set
    private var attackReadyAt = 0

    fun advance() {
        age++
        previousX = x
        previousDepth = depth
        depth -= (enemy?.speed ?: 5f) / TICKS_PER_SECOND
        if (enemy == DefenseEnemy.BOSS) {
            x = lane + .58f * sin(age.toFloat() / TICKS_PER_SECOND * .62f)
        }
    }

    fun attack(tick: Int, playerLane: Float): DefenseBolt? {
        val aimed = warning
        if (aimed != null) {
            if (tick < aimed.firesAt) return null
            warning = null
            attackReadyAt = tick + DEFENSE_ATTACK_COOLDOWN
            return DefenseBolt(x, depth, aimed.lane)
        }
        if (tick >= attackReadyAt && depth <= DEFENSE_ATTACK_DEPTH) {
            warning = DefenseWarning(playerLane, tick + DEFENSE_WARNING_TICKS)
        }
        return null
    }
}

internal data class DefenseWarning(val lane: Float, val firesAt: Int)

internal class DefenseBolt(private val originLane: Float, private val originDepth: Float, val aimLane: Float) {
    var depth = originDepth
        private set
    val lane: Float get() = aimLane + (originLane - aimLane) * depth / originDepth

    fun advance() {
        depth = (depth - DEFENSE_BOLT_SPEED / TICKS_PER_SECOND).coerceAtLeast(0f)
    }
}

internal data class DefenseChest(val lane: Float, val depth: Float, val opensAt: Int)
internal data class DefenseImpact(val lane: Float, val depth: Float, val tick: Int, val damage: Int, val burn: Boolean)
internal data class DefenseBreak(val lane: Float, val depth: Float, val tick: Int, val enemy: DefenseEnemy)
internal data class DefenseArc(val fromLane: Float, val fromDepth: Float, val toLane: Float, val toDepth: Float, val tick: Int)
private data class DefenseContact(val target: DefenseTarget, val fraction: Float)

internal class DefenseRun(seed: Int, private val waves: List<DefenseWave> = defenseWaves(seed)) {
    init { require(waves.isNotEmpty()) }

    private val random = Random(seed xor 102701)
    private val activeTargets = mutableListOf<DefenseTarget>()
    val targets: List<DefenseTarget> get() = activeTargets
    private val activeBullets = mutableListOf<Bullet>()
    val bullets: List<Bullet> get() = activeBullets
    private val waitingChests = ArrayDeque<DefenseChest>()
    val chests: List<DefenseChest> get() = waitingChests
    private val activeImpacts = mutableListOf<DefenseImpact>()
    val impacts: List<DefenseImpact> get() = activeImpacts
    private val activeBreaks = mutableListOf<DefenseBreak>()
    val breaks: List<DefenseBreak> get() = activeBreaks
    private val activeArcs = mutableListOf<DefenseArc>()
    val arcs: List<DefenseArc> get() = activeArcs
    private val activeBolts = mutableListOf<DefenseBolt>()
    val bolts: List<DefenseBolt> get() = activeBolts
    private val contacts = mutableListOf<DefenseContact>()

    var phase = DefensePhase.RUNNING
        private set
    var tick = 0
        private set
    val seconds: Int get() = tick / TICKS_PER_SECOND
    val secondsLeft: Int get() = DEFENSE_SECONDS - seconds
    var wave = 1
        private set
    val waveCount: Int get() = waves.size
    var wavesCleared = 0
        private set
    val waveProgress: Float get() = if (phase == DefensePhase.WON) 1f else
        ((tick - waveStartedAt).toFloat() / (if (wave == waveCount) {
            DEFENSE_SECONDS * TICKS_PER_SECOND - waveStartedAt
        } else {
            WAVE_SECONDS * TICKS_PER_SECOND
        })).coerceIn(0f, 1f)
    var lane = 0f
        private set
    var hearts = DEFENSE_MAX_HEARTS
        private set
    var squad = 1
        private set
    var damage = 1
        private set
    var rate = 5
        private set
    var pierce = 0
        private set
    var burn = 0
        private set
    var armor = 0
        private set
    var lightning = 0
        private set
    var hasPet = false
        private set
    var petLane = 0f
        private set
    var kills = 0
        private set
    var cardsCollected = 0
        private set
    var lastUpgrade: DefenseUpgrade? = null
        private set
    var lastUpgradeAt = 0
        private set
    var choices: List<DefenseUpgrade> = emptyList()
        private set

    private var waveStartedAt = 0
    private var nextEnemy = 0
    private var nextCard = 0
    private var petReadyAt = 0
    private var lightningReadyAt = 0
    private var remoteDamageReadyAt = 0
    private var aim = 0f
    private var pendingTicks = 0.0
    private var volleyProgress = 0

    fun steer(lane: Float) { aim = lane.coerceIn(-.9f, .9f) }
    fun pause() { if (phase == DefensePhase.RUNNING) phase = DefensePhase.PAUSED }
    fun resume() { if (phase == DefensePhase.PAUSED) phase = DefensePhase.RUNNING }

    fun choose(upgrade: DefenseUpgrade): Boolean {
        if (phase != DefensePhase.CHOOSING || upgrade !in choices) return false
        apply(upgrade)
        choices = emptyList()
        phase = DefensePhase.RUNNING
        return true
    }

    fun step(seconds: Float) {
        if (phase != DefensePhase.RUNNING || !seconds.isFinite() || seconds <= 0f) return
        pendingTicks += minOf(seconds, .05f).toDouble() * TICKS_PER_SECOND
        while (pendingTicks >= 1 && phase == DefensePhase.RUNNING) {
            pendingTicks--
            advanceTick()
        }
    }

    private fun advanceTick() {
        tick++
        if (wave < waveCount && tick - waveStartedAt >= WAVE_SECONDS * TICKS_PER_SECOND) {
            wavesCleared = wave
            wave++
            waveStartedAt = tick
            nextEnemy = 0
            nextCard = 0
        }
        spawnDueTargets()
        lane += (aim - lane) * (34f / TICKS_PER_SECOND)
        if (hasPet) petLane += (lane - petLane) * (9f / TICKS_PER_SECOND)
        activeImpacts.removeAll { tick - it.tick > TICKS_PER_SECOND / 2 }
        activeArcs.removeAll { tick - it.tick >= DEFENSE_EFFECT_TICKS }
        activeBreaks.removeAll { tick - it.tick >= DEFENSE_EFFECT_TICKS }
        for (target in activeTargets) {
            target.advance()
            val burned = target.combat.tickBurn(tick)
            if (burned > 0) {
                activeImpacts += DefenseImpact(target.x, target.depth, tick, burned, true)
                if (target.combat.hp == 0) defeat(target)
            }
        }
        if (phase == DefensePhase.WON) return
        activeTargets.sortBy { it.depth }
        advanceBullets()
        if (phase == DefensePhase.WON) return
        if (tick >= DEFENSE_SECONDS * TICKS_PER_SECOND) {
            phase = DefensePhase.TIMED_OUT
            return
        }
        resolveDefenseLine()
        advanceEnemyAttacks()
        if (phase == DefensePhase.LOST) return
        val chest = waitingChests.firstOrNull()
        if (chest != null && chest.opensAt <= tick) {
            waitingChests.removeFirst()
            offerUpgrades()
            return
        }

        volleyProgress += rate
        if (volleyProgress >= TICKS_PER_SECOND) {
            volleyProgress -= TICKS_PER_SECOND
            repeat(squad) { index ->
                val muzzleLane = droneLane(lane, index, squad)
                activeBullets += Bullet(0f, muzzleLane, lane, damage, DEFENSE_SPAWN_DEPTH, burn, armor, pierce,
                    aimSlope(muzzleLane))
            }
        }
    }

    private fun aimSlope(muzzleLane: Float): Float {
        var best: DefenseTarget? = null
        var nearest = DEFENSE_AIM_CORRECTION
        for (target in activeTargets) {
            val offset = abs(target.x - muzzleLane)
            if (offset >= nearest || target.combat.hp == 0) continue
            best = target
            nearest = offset
        }
        val target = best ?: return 0f
        val speed = target.enemy?.speed ?: 5f
        val interceptDepth = maxOf(1f, target.depth * BULLET_SPEED / (BULLET_SPEED + speed))
        val maxSlope = DEFENSE_AIM_CORRECTION / DEFENSE_SPAWN_DEPTH
        return ((target.x - muzzleLane) / interceptDepth).coerceIn(-maxSlope, maxSlope)
    }

    private fun spawnDueTargets() {
        val spec = waves[wave - 1]
        val elapsed = (tick - waveStartedAt) / TICKS_PER_SECOND
        while (nextEnemy < spec.enemies.size && spec.enemies[nextEnemy].second <= elapsed) {
            val spawn = spec.enemies[nextEnemy++]
            activeTargets += DefenseTarget(spawn.lane, spawn.hp, enemy = spawn.enemy)
        }
        while (nextCard < spec.cards.size && spec.cards[nextCard].second <= elapsed) {
            val spawn = spec.cards[nextCard++]
            if (canApply(spawn.upgrade)) {
                activeTargets += DefenseTarget(spawn.lane, spawn.hp, upgrade = spawn.upgrade)
            }
        }
    }

    private fun advanceBullets() {
        val iterator = activeBullets.iterator()
        while (iterator.hasNext() && phase == DefensePhase.RUNNING) {
            val bullet = iterator.next()
            val previous = bullet.position
            bullet.advance()
            contacts.clear()
            for (target in activeTargets) {
                if (target.depth > bullet.position) break
                if (target.combat.hp == 0 || target.previousDepth <= previous) continue
                val initialGap = target.previousDepth - previous
                val finalGap = target.depth - bullet.position
                val fraction = initialGap / (initialGap - finalGap)
                val depth = previous + (bullet.position - previous) * fraction
                val targetLane = target.previousX + (target.x - target.previousX) * fraction
                if (abs(targetLane - bullet.laneAt(depth)) <= target.radius) {
                    contacts += DefenseContact(target, fraction)
                }
            }
            if (contacts.size > 1) contacts.sortBy { it.fraction }
            for ((target) in contacts) {
                if (target.combat.hp == 0) continue
                val mark = target.enemy != null && hasPet && tick >= petReadyAt
                if (mark) petReadyAt = tick + ARMOR_DURATION
                val before = target.combat.hp
                if (target.upgrade != null) {
                    target.combat.takeDamage(bullet.damage)
                } else {
                    target.combat.hit(bullet, tick, mark)
                }
                bullet.hit()
                activeImpacts += DefenseImpact(target.x, target.depth, tick, before - target.combat.hp, false)
                if (target.combat.hp == 0) defeat(target)
                if (target.enemy != null && phase == DefensePhase.RUNNING) chainLightning(target)
                if (bullet.hitsRemaining == 0 || phase == DefensePhase.WON) break
            }
            if (bullet.hitsRemaining == 0 || bullet.reachedLimit) iterator.remove()
        }
    }

    private fun chainLightning(origin: DefenseTarget) {
        if (lightning == 0 || tick < lightningReadyAt) return
        val hit = mutableSetOf(origin)
        var source = origin
        repeat(lightning) {
            var next: DefenseTarget? = null
            var distance = 1f
            for (target in activeTargets) {
                if (target.enemy == null || target.combat.hp == 0 || target in hit) continue
                val dx = (target.x - source.x) / .42f
                val dz = (target.depth - source.depth) / 18f
                val squared = dx * dx + dz * dz
                if (squared < distance) {
                    distance = squared
                    next = target
                }
            }
            val target = next ?: return
            hit += target
            lightningReadyAt = tick + LIGHTNING_COOLDOWN
            activeArcs += DefenseArc(source.x, source.depth, target.x, target.depth, tick)
            val before = target.combat.hp
            target.combat.takeDamage(lightning)
            activeImpacts += DefenseImpact(target.x, target.depth, tick, before - target.combat.hp, false)
            if (target.combat.hp == 0) defeat(target)
            if (phase == DefensePhase.WON) return
            source = target
        }
    }

    private fun advanceEnemyAttacks() {
        if (phase != DefensePhase.RUNNING) return
        val bolts = activeBolts.iterator()
        while (bolts.hasNext()) {
            val bolt = bolts.next()
            bolt.advance()
            if (bolt.depth > 0f) continue
            bolts.remove()
            if (tick >= remoteDamageReadyAt && abs(lane - bolt.aimLane) <= DEFENSE_REMOTE_HIT_RADIUS) {
                hearts--
                remoteDamageReadyAt = tick + TICKS_PER_SECOND
                if (hearts == 0) {
                    phase = DefensePhase.LOST
                    return
                }
            }
        }
        for (target in activeTargets) {
            if (target.enemy == DefenseEnemy.SHOOTER) {
                target.attack(tick, lane)?.let { activeBolts += it }
            }
        }
    }

    private fun resolveDefenseLine() {
        activeTargets.removeAll { target ->
            when {
                target.combat.hp == 0 -> true
                target.depth > 0f -> false
                else -> {
                    hearts = (hearts - (target.enemy?.leaks ?: 0)).coerceAtLeast(0)
                    true
                }
            }
        }
        if (hearts == 0) phase = DefensePhase.LOST
    }

    private fun defeat(target: DefenseTarget) {
        val upgrade = target.upgrade
        if (upgrade != null) {
            if (canApply(upgrade)) {
                cardsCollected++
                apply(upgrade)
            }
            return
        }
        kills++
        val enemy = target.enemy ?: return
        activeBreaks += DefenseBreak(target.x, target.depth, tick, enemy)
        when (enemy) {
            DefenseEnemy.ELITE -> waitingChests.add(DefenseChest(target.x, target.depth, tick + 84))
            DefenseEnemy.BOSS -> {
                wavesCleared = waveCount
                phase = DefensePhase.WON
            }
            else -> Unit
        }
    }

    private fun offerUpgrades() {
        val pool = DefenseUpgrade.entries.filter { upgrade ->
            canApply(upgrade) && when (upgrade) {
                DefenseUpgrade.DRONE -> wave == 4 || wave == 6
                DefenseUpgrade.PET -> wave >= 2
                else -> true
            }
        }
        choices = pool.shuffled(random).take(3)
        if (choices.isNotEmpty()) phase = DefensePhase.CHOOSING
    }

    private fun canApply(upgrade: DefenseUpgrade): Boolean = when (upgrade) {
        DefenseUpgrade.DAMAGE -> true
        DefenseUpgrade.RATE -> rate < GateStat.FIRE_RATE.maximum
        DefenseUpgrade.PIERCE -> pierce < GateStat.PIERCE.maximum
        DefenseUpgrade.BURN -> burn < GateStat.BURN.maximum
        DefenseUpgrade.ARMOR -> armor < GateStat.ARMOR.maximum
        DefenseUpgrade.LIGHTNING -> lightning < MAX_LIGHTNING_LEVEL
        DefenseUpgrade.DRONE -> squad < GateStat.SQUAD.maximum
        DefenseUpgrade.REPAIR -> hearts < DEFENSE_MAX_HEARTS
        DefenseUpgrade.PET -> !hasPet
    }

    private fun apply(upgrade: DefenseUpgrade) {
        when (upgrade) {
            DefenseUpgrade.DAMAGE -> damage++
            DefenseUpgrade.RATE -> rate++
            DefenseUpgrade.PIERCE -> pierce++
            DefenseUpgrade.BURN -> burn++
            DefenseUpgrade.ARMOR -> armor++
            DefenseUpgrade.LIGHTNING -> lightning++
            DefenseUpgrade.DRONE -> squad++
            DefenseUpgrade.REPAIR -> hearts = minOf(DEFENSE_MAX_HEARTS, hearts + 2)
            DefenseUpgrade.PET -> {
                hasPet = true
                petLane = lane
            }
        }
        lastUpgrade = upgrade
        lastUpgradeAt = tick
    }
}
