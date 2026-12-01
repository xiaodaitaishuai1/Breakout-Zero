package com.mobcoding.zerobreakout

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

internal const val DEFENSE_WARNING_TICKS = 84
internal const val DEFENSE_EFFECT_TICKS = 24
internal const val DEFENSE_COMBO_TICKS = 144
internal const val DEFENSE_REMOTE_HIT_RADIUS = .13f
private const val DEFENSE_AIM_CORRECTION = 400f * .06f / DEFENSE_LANE_SCALE
private const val DEFENSE_ATTACK_DEPTH = 58f
private const val DEFENSE_ATTACK_COOLDOWN = 4 * TICKS_PER_SECOND
private const val DEFENSE_BOLT_SPEED = 100f
private const val LIGHTNING_COOLDOWN = 42
private const val DEFENSE_GATE_DEPTH = 52f
private const val DEFENSE_GATE_SPEED = 4.5f
internal const val DEFENSE_GATE_RADIUS = .24f
internal enum class DefensePhase { RUNNING, PAUSED, CHOOSING, WON, LOST, TIMED_OUT }

internal class DefenseTarget(
    val lane: Float,
    hp: Int = 1,
    val enemy: DefenseEnemy? = null,
    val gate: DefenseGateCharge? = null,
) {
    val maxHp = hp * DEFENSE_POINT
    val combat = CombatTarget(maxHp, DEFENSE_POINT)
    val radius: Float get() = enemy?.radius ?: DEFENSE_GATE_RADIUS
    var x = lane
        private set
    var previousX = x
        private set
    var depth = if (gate == null) DEFENSE_SPAWN_DEPTH else DEFENSE_GATE_DEPTH
        private set
    var previousDepth = depth
        private set
    private var age = 0
    var warning: DefenseWarning? = null
        private set
    private var attackReadyAt = 0
    private var frozenUntil = 0
    private var frostLevel = 0

    fun advance(tick: Int) {
        previousX = x
        previousDepth = depth
        val speed = speedAt(tick)
        depth -= speed / TICKS_PER_SECOND
        if (enemy == DefenseEnemy.BOSS || enemy == DefenseEnemy.MINIBOSS) {
            val amplitude = if (enemy == DefenseEnemy.BOSS) .58f else .24f
            age++
            x = lane + amplitude * sin(age.toFloat() / TICKS_PER_SECOND * .62f)
        }
    }

    fun frozen(tick: Int): Boolean = tick < frozenUntil

    fun speedAt(tick: Int): Float {
        val speed = enemy?.speed ?: DEFENSE_GATE_SPEED
        return if (frozen(tick)) speed * (1f - (frostLevel + 1) * .1f) else speed
    }

    fun freeze(level: Int, tick: Int) {
        frostLevel = level
        frozenUntil = tick + TICKS_PER_SECOND
    }

    fun attack(tick: Int, playerLane: Float): DefenseBolt? {
        val aimed = warning
        if (aimed != null) {
            if (tick < aimed.firesAt) return null
            warning = null
            attackReadyAt = tick + DEFENSE_ATTACK_COOLDOWN
            return DefenseBolt(x, depth, aimed.lane)
        }
        val attackDepth = if (enemy == DefenseEnemy.BOSS) 80f else DEFENSE_ATTACK_DEPTH
        if (tick >= attackReadyAt && depth <= attackDepth) {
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
internal data class DefensePulse(val lane: Float, val depth: Float, val tick: Int)
private data class DefenseContact(val target: DefenseTarget, val fraction: Float)

internal class DefenseRun(
    seed: Int,
    val stage: DefenseStage = DefenseStage.OUTPOST,
    val density: Int = DEFENSE_DEFAULT_DENSITY,
    private val waves: List<DefenseWave> = defenseWaves(seed, stage, density),
    private val build: DefenseBuild = DefenseBuild(),
) {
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
    private val activePulses = mutableListOf<DefensePulse>()
    val pulses: List<DefensePulse> get() = activePulses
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
    val hearts: Int get() = build.hearts
    val squad: Int get() = build.squad
    val damage: Int get() = build.damage / DEFENSE_POINT
    val rate: Int get() = build.level(DefenseUpgrade.RATE)
    val pierce: Int get() = build.level(DefenseUpgrade.PIERCE)
    val burn: Int get() = build.level(DefenseUpgrade.BURN)
    val armor: Int get() = build.level(DefenseUpgrade.ARMOR)
    val lightning: Int get() = build.level(DefenseUpgrade.LIGHTNING)
    val ice: Int get() = build.level(DefenseUpgrade.ICE)
    val shockwave: Int get() = build.level(DefenseUpgrade.SHOCKWAVE)
    val intercept: Int get() = build.level(DefenseUpgrade.INTERCEPT)
    val shieldReady: Boolean get() = intercept > 0 && tick >= shieldReadyAt
    val hasPet: Boolean get() = build.level(DefenseUpgrade.PET) > 0
    var petLane = 0f
        private set
    var kills = 0
        private set
    var lastKillAt = 0
        private set
    private var killStreak = 0
    val combo: Int get() = if (tick - lastKillAt < DEFENSE_COMBO_TICKS) killStreak else 0
    var lastUpgrade: String? = null
        private set
    var lastUpgradeAt = 0
        private set
    var choices: List<DefenseReward> = emptyList()
        private set
    val choosingWaveReward: Boolean get() = phase == DefensePhase.CHOOSING && wavesCleared == wave

    private var waveStartedAt = 0
    private var nextEnemy = 0
    private var nextGate = 0
    private var petReadyAt = 0
    private var lightningReadyAt = 0
    private var shockwaveReadyAt = 0
    private var shieldUsedAt: Int? = null
    private val shieldReadyAt: Int
        get() = shieldUsedAt?.let { it + (15 - 3 * intercept) * TICKS_PER_SECOND } ?: 0
    private var remoteDamageReadyAt = 0
    private var aim = 0f
    private var pendingTicks = 0.0
    private var volleyProgress = 0

    fun steer(lane: Float) { aim = lane.coerceIn(-.9f, .9f) }
    fun pause() { if (phase == DefensePhase.RUNNING) phase = DefensePhase.PAUSED }
    fun resume() { if (phase == DefensePhase.PAUSED) phase = DefensePhase.RUNNING }

    fun choose(reward: DefenseReward): Boolean {
        if (phase != DefensePhase.CHOOSING || reward !in choices) return false
        val startNextWave = choosingWaveReward
        build.apply(reward)
        if (reward.upgrade == DefenseUpgrade.PET) petLane = lane
        showUpgrade(reward.title)
        choices = emptyList()
        phase = DefensePhase.RUNNING
        if (startNextWave) {
            wave++
            waveStartedAt = tick
            nextEnemy = 0
            nextGate = 0
            spawnDueTargets()
        }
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
        spawnDueTargets()
        lane += (aim - lane) * (34f / TICKS_PER_SECOND)
        if (hasPet) petLane += (lane - petLane) * (9f / TICKS_PER_SECOND)
        activeImpacts.removeAll { tick - it.tick > TICKS_PER_SECOND / 2 }
        activeArcs.removeAll { tick - it.tick >= DEFENSE_EFFECT_TICKS }
        activeBreaks.removeAll { tick - it.tick >= DEFENSE_EFFECT_TICKS }
        activePulses.removeAll { tick - it.tick >= DEFENSE_EFFECT_TICKS }
        for (target in activeTargets) {
            target.advance(tick)
            if (target.gate != null) continue
            val burned = target.combat.tickBurn(tick)
            if (burned > 0) {
                activeImpacts += DefenseImpact(target.x, target.depth, tick, burned, true)
                if (target.combat.hp == 0) defeat(target)
                if (phase == DefensePhase.WON) return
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
        if (wave < waveCount && tick - waveStartedAt >= WAVE_SECONDS * TICKS_PER_SECOND) {
            wavesCleared = wave
            offerRewards()
            return
        }
        val chest = waitingChests.firstOrNull()
        if (chest != null && chest.opensAt <= tick) {
            waitingChests.removeFirst()
            offerRewards()
            return
        }

        volleyProgress += rate
        if (volleyProgress >= TICKS_PER_SECOND) {
            volleyProgress -= TICKS_PER_SECOND
            repeat(squad) { index ->
                val muzzleLane = droneLane(lane, index, squad)
                activeBullets += Bullet(0f, muzzleLane, lane, build.damage, DEFENSE_SPAWN_DEPTH,
                    burn, armor, pierce, aimSlope(muzzleLane))
            }
        }
    }

    private fun offerRewards() {
        choices = build.offer(random)
        phase = DefensePhase.CHOOSING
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
        val speed = target.speedAt(tick)
        val interceptDepth = maxOf(1f, target.depth * BULLET_SPEED / (BULLET_SPEED + speed))
        val maxSlope = DEFENSE_AIM_CORRECTION / DEFENSE_SPAWN_DEPTH
        return ((target.x - muzzleLane) / interceptDepth).coerceIn(-maxSlope, maxSlope)
    }

    private fun spawnDueTargets() {
        val spec = waves[wave - 1]
        val elapsed = tick - waveStartedAt
        while (nextEnemy < spec.enemies.size && spec.enemies[nextEnemy].atTick <= elapsed) {
            val spawn = spec.enemies[nextEnemy++]
            activeTargets += DefenseTarget(spawn.lane, spawn.hp, enemy = spawn.enemy)
        }
        while (nextGate < spec.gates.size && spec.gates[nextGate].second * TICKS_PER_SECOND <= elapsed) {
            val spawn = spec.gates[nextGate++]
            activeTargets += DefenseTarget(spawn.lane, gate = DefenseGateCharge(spawn.gate, spawn.requiredDamage))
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
                val gate = target.gate
                if (gate != null) {
                    gate.hit(bullet.damage)
                    if (gate.hp == 0) {
                        collectGate(gate)
                        activeTargets.remove(target)
                    }
                    continue
                }
                val mark = hasPet && tick >= petReadyAt
                if (mark) petReadyAt = tick + ARMOR_DURATION
                val before = target.combat.hp
                target.combat.hit(bullet, tick, mark)
                bullet.hit()
                activeImpacts += DefenseImpact(target.x, target.depth, tick, before - target.combat.hp, false)
                if (target.combat.hp == 0) {
                    defeat(target)
                    if (phase == DefensePhase.RUNNING) triggerShockwave(target)
                } else if (ice > 0) {
                    target.freeze(ice, tick)
                }
                if (phase == DefensePhase.RUNNING) chainLightning(target)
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
            skillDamage(target, lightning)
            if (phase == DefensePhase.WON) return
            source = target
        }
    }

    private fun triggerShockwave(origin: DefenseTarget) {
        if (shockwave == 0 || tick < shockwaveReadyAt) return
        shockwaveReadyAt = tick + TICKS_PER_SECOND
        activePulses += DefensePulse(origin.x, origin.depth, tick)
        for (target in activeTargets) {
            if (target.enemy == null || target.combat.hp == 0) continue
            val dx = (target.x - origin.x) / .36f
            val dz = (target.depth - origin.depth) / 13f
            if (dx * dx + dz * dz <= 1f) skillDamage(target, shockwave)
            if (phase == DefensePhase.WON) return
        }
    }

    private fun skillDamage(target: DefenseTarget, points: Int) {
        val before = target.combat.hp
        target.combat.takeDamage(points * DEFENSE_POINT)
        activeImpacts += DefenseImpact(target.x, target.depth, tick, before - target.combat.hp, false)
        if (target.combat.hp == 0) defeat(target)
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
                if (shieldReady) {
                    shieldUsedAt = tick
                    showUpgrade("护盾拦截")
                    continue
                }
                build.loseHearts(1)
                remoteDamageReadyAt = tick + TICKS_PER_SECOND
                if (hearts == 0) {
                    phase = DefensePhase.LOST
                    return
                }
            }
        }
        for (target in activeTargets) {
            if (target.enemy == DefenseEnemy.SHOOTER || target.enemy == DefenseEnemy.MINIBOSS ||
                target.enemy == DefenseEnemy.BOSS) {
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
                    val gate = target.gate
                    if (gate == null) {
                        build.loseHearts(target.enemy?.leaks ?: 0)
                    } else {
                        collectGate(gate)
                    }
                    true
                }
            }
        }
        if (hearts == 0) phase = DefensePhase.LOST
    }

    private fun collectGate(gate: DefenseGateCharge) {
        val reward = gate.reward
        if (reward == 0) return
        build.collectGate(gate.kind, reward)
        showUpgrade("${gate.kind.label} +${formatDefensePoints(reward)}")
    }

    private fun defeat(target: DefenseTarget) {
        val enemy = target.enemy ?: return
        kills++
        killStreak = combo + 1
        lastKillAt = tick
        activeBreaks += DefenseBreak(target.x, target.depth, tick, enemy)
        when (enemy) {
            DefenseEnemy.ELITE, DefenseEnemy.MINIBOSS -> waitingChests.add(DefenseChest(target.x, target.depth, tick + 84))
            DefenseEnemy.BOSS -> {
                wavesCleared = waveCount
                phase = DefensePhase.WON
            }
            else -> Unit
        }
    }

    private fun showUpgrade(label: String) {
        lastUpgrade = label
        lastUpgradeAt = tick
    }
}
