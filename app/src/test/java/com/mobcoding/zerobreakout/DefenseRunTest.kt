package com.mobcoding.zerobreakout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class DefenseRunTest {
    @Test fun openingEnemiesAreSpreadAcrossTheFieldWithUnevenTiming() {
        for (stage in DefenseStage.entries) {
            val opening = defenseWaves(7, stage, 200).first().enemies.filter { it.second < 3 }
            assertTrue(opening.maxOf { it.lane } - opening.minOf { it.lane } >= .25f)
            assertTrue(opening.map { it.lane }.distinct().size >= 4)
            assertTrue(opening.zipWithNext { a, b -> b.atTick - a.atTick }.distinct().size > 1)
            assertTrue(opening != defenseWaves(11, stage, 200).first().enemies.filter { it.second < 3 })
        }
    }
    @Test fun densityScalesTheRegularEnemyCountAcrossEveryStage() {
        for (stage in DefenseStage.entries) {
            for (density in listOf(100, 200, 400, 1000)) {
                val waves = defenseWaves(7, stage, density)
                assertEquals(8, waves.size)
                assertEquals(listOf(18, 24, 24, 30, 36, 42, 48, 48).map { it * density / 100 },
                    waves.map { wave -> wave.enemies.count { !it.enemy.commander } })
                assertEquals(listOf(2, 4, 6), waves.mapIndexedNotNull { index, wave ->
                    (index + 1).takeIf { wave.enemies.any { it.enemy == DefenseEnemy.ELITE } }
                })
                assertEquals(listOf(3, 5, 7), waves.mapIndexedNotNull { index, wave ->
                    (index + 1).takeIf { wave.enemies.any { it.enemy == DefenseEnemy.MINIBOSS } }
                })
            }
        }
    }

    @Test fun highDensitySpawnsWideRowsTogetherInEveryWave() {
        for (stage in DefenseStage.entries) {
            for (density in listOf(400, 1000)) {
                for (wave in defenseWaves(7, stage, density)) {
                    val openingRow = wave.enemies.filter {
                        !it.enemy.commander && it.atTick < TICKS_PER_SECOND / 5
                    }
                    assertTrue(openingRow.size >= 9)
                    assertTrue(openingRow.minOf { it.lane } < -.8f)
                    assertTrue(openingRow.maxOf { it.lane } > .8f)
                    assertTrue(openingRow.zipWithNext().any { (left, right) -> left.atTick != right.atTick })
                }
            }
        }
    }

    @Test fun ordinaryEnemyHealthIncreasesByMoreOnEachWave() {
        for (stage in DefenseStage.entries) {
            val hp = defenseWaves(7, stage, 200).map { wave ->
                wave.enemies.first { it.enemy == DefenseEnemy.SCOUT }.hp
            }
            val increases = hp.zipWithNext { before, after -> after - before }
            assertTrue(increases.first() > 0)
            assertTrue(increases.zipWithNext().all { (before, after) -> after > before })
            assertTrue(hp.last() >= 100)
        }
    }

    @Test fun rapidlyDestroyedEnemiesBuildAComboThatExpiresAfterADrySpell() {
        val run = DefenseRun(1, waves = listOf(DefenseWave(
            List(3) { DefenseSpawn(0, DefenseEnemy.SCOUT, 0f, 1) },
        )))
        advance(run, 1.7f)
        assertEquals(3, run.kills)
        assertEquals(3, run.combo)
        run.pause()
        advance(run, 3f)
        assertEquals(3, run.combo)
        run.resume()
        advance(run, 2f)
        assertEquals(0, run.combo)
    }

    @Test fun waveCompletionPausesForOneChoiceBeforeTheNextWaveSpawns() {
        val nextWave = DefenseWave(listOf(DefenseSpawn(0, DefenseEnemy.SCOUT, .8f, 5)))
        val run = DefenseRun(5, waves = listOf(DefenseWave(emptyList()), nextWave))
        advance(run, 21f)
        assertEquals(DefensePhase.CHOOSING, run.phase)
        assertEquals(1, run.wave)
        assertEquals(1, run.wavesCleared)
        assertEquals(20, run.seconds)
        assertEquals(3, run.choices.map { it.upgrade }.distinct().size)
        assertTrue(run.targets.isEmpty())
        val options = run.choices
        advance(run, 2f)
        assertEquals(20, run.seconds)
        assertEquals(options, run.choices)
        assertTrue(run.choose(options.first()))
        assertFalse(run.choose(options.first()))
        assertEquals(2, run.wave)
        assertEquals(20, run.seconds)
        assertEquals(1, run.targets.size)
    }

    @Test fun fractionalGateChargeKeepsPrecisionUntilPayout() {
        val gate = DefenseGateCharge(DefenseGate.DAMAGE)
        assertEquals(0, gate.reward)
        gate.hit(180)
        assertEquals(18, gate.reward)
        repeat(4) { gate.hit(180) }
        assertEquals(90, gate.reward)
        repeat(120) { gate.hit(180) }
        assertEquals(200, gate.reward)
    }

    @Test fun laterGatesRequireMoreDamageButKeepTheirRewardCap() {
        for (kind in DefenseGate.entries) {
            val gates = defenseWaves(7, DefenseStage.OUTPOST, 200).map { wave ->
                wave.gates.single { it.gate == kind }
            }
            assertTrue(gates.zipWithNext().all { (before, after) -> after.requiredDamage > before.requiredDamage })
            val gate = DefenseGateCharge(kind, gates.last().requiredDamage)
            gate.hit(kind.baseRequiredDamage * DEFENSE_POINT)
            assertTrue(gate.hp > 0)
            assertTrue(gate.reward in 1 until kind.cap)
            gate.hit(gate.hp)
            assertEquals(0, gate.hp)
            assertEquals(kind.cap, gate.reward)
        }
    }

    @Test fun fractionalDroneCreditCarriesAcrossGates() {
        val build = DefenseBuild()
        build.collectGate(DefenseGate.DRONE, 60)
        assertEquals(1, build.squad)
        build.collectGate(DefenseGate.DRONE, 40)
        assertEquals(2, build.squad)
        build.collectGate(DefenseGate.DAMAGE, 80)
        assertEquals(180, build.damage)
    }

    @Test fun stagesUnlockInOrderAndDensityIsClampedAndSnapped() {
        assertEquals(100, defenseDensity(-25))
        assertEquals(200, defenseDensity(DEFENSE_DEFAULT_DENSITY))
        assertEquals(225, defenseDensity(218))
        assertEquals(1000, defenseDensity(1200))
        assertEquals(1, DefenseStage.OUTPOST.unlockAfterWin(0))
        assertEquals(2, DefenseStage.JUNCTION.unlockAfterWin(1))
        assertEquals(2, DefenseStage.FOUNDRY.unlockAfterWin(2))
        assertEquals(2, DefenseStage.OUTPOST.unlockAfterWin(2))
    }

    @Test fun seededRewardsShowUniqueOptionsAndRespectRemainingLevels() {
        val build = DefenseBuild().apply {
            apply(DefenseReward(DefenseUpgrade.LIGHTNING, 2))
            apply(DefenseReward(DefenseUpgrade.ICE, 2))
            apply(DefenseReward(DefenseUpgrade.ICE, 1))
        }
        assertEquals(build.offer(Random(123)), build.offer(Random(123)))
        val rolls = (1..30).flatMap { seed ->
            val offers = build.offer(Random(seed))
            assertEquals(3, offers.map { it.upgrade }.distinct().size)
            offers
        }
        assertTrue(rolls.none { it.upgrade == DefenseUpgrade.ICE })
        assertTrue(rolls.any { it.upgrade == DefenseUpgrade.LIGHTNING })
        assertTrue(rolls.filter { it.upgrade == DefenseUpgrade.LIGHTNING }.all { it.amount == 1 })
        assertTrue(rolls.all { it.amount in 1..it.upgrade.maxRoll })
    }
    @Test fun aLivingBossCausesTimeoutAtThreeMinutesAtEveryFrameRate() {
        for (fps in listOf(30, 60, 120)) {
            val boss = DefenseSpawn(0, DefenseEnemy.BOSS, 0f, 1000)
            val waves = List(7) { DefenseWave(emptyList()) } + DefenseWave(listOf(boss))
            val run = DefenseRun(seed = 1, waves = waves)
            repeat(7) {
                advance(run, 20f, fps)
                assertTrue(run.choosingWaveReward)
                assertTrue(run.choose(run.choices.first { it.upgrade != DefenseUpgrade.DAMAGE &&
                    it.upgrade != DefenseUpgrade.DRONE && it.upgrade != DefenseUpgrade.RATE }))
            }
            assertEquals(8, run.wave)
            assertEquals(DefenseEnemy.BOSS, run.targets.single().enemy)
            assertEquals(40, run.secondsLeft)
            assertEquals(DefensePhase.RUNNING, run.phase)
            advance(run, 39f, fps)
            assertEquals(179, run.seconds)
            advance(run, 2f, fps)
            assertEquals(180, run.seconds)
            assertEquals(0, run.secondsLeft)
            assertEquals(DefensePhase.TIMED_OUT, run.phase)
            assertTrue(run.targets.single().combat.hp > 0)
        }
    }

    @Test fun aLethalHitOnTheDeadlineWins() {
        val build = DefenseBuild().apply {
            repeat(5) { apply(DefenseReward(DefenseUpgrade.RATE, 1)) }
        }
        val boss = DefenseSpawn(179, DefenseEnemy.BOSS, 0f, 5, offsetTicks = 73)
        val run = DefenseRun(seed = 1, waves = listOf(DefenseWave(listOf(boss))), build = build)
        advance(run, 181f, fps = TICKS_PER_SECOND)
        assertEquals(DEFENSE_SECONDS * TICKS_PER_SECOND, run.tick)
        assertEquals(DefensePhase.WON, run.phase)
    }

    @Test fun bulletsReachEnemiesInTheTopQuarterOfTheField() {
        val run = DefenseRun(seed = 1, waves = listOf(
            DefenseWave(listOf(DefenseSpawn(0, DefenseEnemy.SCOUT, 0f, 1))),
        ))
        advance(run, 1.4f)
        assertEquals(1, run.kills)
        assertTrue(run.impacts.single().depth > DEFENSE_SPAWN_DEPTH * .75f)
    }

    @Test fun weakAimReachesAnOffCenterTargetWithinTheCorrectionWindow() {
        fun runAt(lane: Float) = DefenseRun(seed = 1, waves = listOf(
            DefenseWave(listOf(DefenseSpawn(0, DefenseEnemy.SCOUT, lane, 1))),
        ))
        val close = runAt(.13f)
        val far = runAt(.20f)
        advance(close, 1.4f)
        advance(far, 1.4f)
        assertEquals(1, close.kills)
        assertEquals(0, far.kills)
        assertTrue(close.bullets.all { abs(it.laneAt(DEFENSE_SPAWN_DEPTH) - it.lane) <= .147f })
        assertTrue(far.bullets.all { it.laneAt(DEFENSE_SPAWN_DEPTH) == it.lane })
    }

    @Test fun slantedProjectilePiercesTwoTargetsInContactOrder() {
        val build = DefenseBuild().apply { apply(DefenseReward(DefenseUpgrade.PIERCE, 1)) }
        val run = DefenseRun(seed = 1, build = build, waves = listOf(DefenseWave(
            enemies = listOf(
                DefenseSpawn(1, DefenseEnemy.SCOUT, .13f, 1),
                DefenseSpawn(1, DefenseEnemy.RUNNER, .13f, 1),
            ),
        )))
        advance(run, 2.2f)
        assertEquals(2, run.kills)
        val hits = run.impacts.filter { it.lane == .13f }
        assertEquals(2, hits.size)
        assertTrue(hits[0].depth < hits[1].depth)
        assertTrue(hits.last().tick - hits.first().tick < TICKS_PER_SECOND / 5)
    }

    @Test fun oneBulletKillsExactlyOnePlusItsPierceInOverlappingEnemies() {
        for (pierce in 0..2) {
            val build = DefenseBuild()
            if (pierce > 0) build.apply(DefenseReward(DefenseUpgrade.PIERCE, pierce))
            val overlapping = List(5) { DefenseSpawn(0, DefenseEnemy.SCOUT, 0f, 1) }
            val run = DefenseRun(seed = 1, waves = listOf(DefenseWave(overlapping)), build = build)
            while (run.kills == 0 && run.tick < 2 * TICKS_PER_SECOND) run.step(1f / TICKS_PER_SECOND)
            assertEquals(pierce + 1, run.kills)
            assertEquals(pierce + 1, run.impacts.size)
        }
    }

    @Test fun fractionalDamageIsActuallyDeductedWithIntegerHud() {
        val build = DefenseBuild().apply { collectGate(DefenseGate.DAMAGE, 80) }
        val run = DefenseRun(1, waves = listOf(DefenseWave(
            listOf(DefenseSpawn(0, DefenseEnemy.SCOUT, 0f, 2)),
        )), build = build)
        while (run.impacts.isEmpty() && run.tick < 2 * TICKS_PER_SECOND) run.step(1f / TICKS_PER_SECOND)
        assertEquals(1, run.damage)
        assertEquals(180, run.impacts.single().damage)
        assertEquals(20, run.targets.single().combat.hp)
    }

    @Test fun shooterWarnsAtAFixedLaneAndTheVolleyCanBeDodged() {
        fun shooterRun() = DefenseRun(seed = 1, waves = listOf(DefenseWave(
            listOf(DefenseSpawn(0, DefenseEnemy.SHOOTER, .6f, 20)),
        )))
        val stay = shooterRun()
        val dodge = shooterRun()
        advance(stay, 4.05f)
        advance(dodge, 4.05f)
        val warning = dodge.targets.single().warning!!
        assertEquals(0f, warning.lane)
        assertTrue(warning.firesAt - dodge.tick in 78..84)
        dodge.steer(-.54f)
        advance(dodge, 1.4f)
        advance(stay, 1.4f)
        assertEquals(7, stay.hearts)
        assertEquals(8, dodge.hearts)
    }

    @Test fun destroyingShooterDuringWarningCancelsTheShot() {
        val run = DefenseRun(seed = 1, waves = listOf(DefenseWave(
            listOf(DefenseSpawn(0, DefenseEnemy.SHOOTER, .55f, 1)),
        )))
        advance(run, 4.05f)
        assertTrue(run.targets.single().warning != null)
        run.steer(.55f)
        advance(run, 1.4f)
        assertEquals(1, run.kills)
        assertTrue(run.bolts.isEmpty())
        assertEquals(8, run.hearts)
    }

    @Test fun simultaneousEnemyShotsOnlyTakeOneHeart() {
        val run = DefenseRun(seed = 1, waves = listOf(DefenseWave(
            listOf(DefenseSpawn(0, DefenseEnemy.SHOOTER, -.6f, 20), DefenseSpawn(0, DefenseEnemy.SHOOTER, .6f, 20)),
        )))
        advance(run, 5.5f)
        assertEquals(7, run.hearts)
    }

    @Test fun shieldBlocksOneShotAndRechargesAfterSixSecondsAtLevelThree() {
        val build = DefenseBuild().apply {
            apply(DefenseReward(DefenseUpgrade.INTERCEPT, 2))
            apply(DefenseReward(DefenseUpgrade.INTERCEPT, 1))
        }
        val run = DefenseRun(1, waves = listOf(DefenseWave(
            listOf(DefenseSpawn(0, DefenseEnemy.SHOOTER, .60f, 20)),
        )), build = build)
        assertTrue(run.shieldReady)
        while (run.shieldReady && run.tick < 6 * TICKS_PER_SECOND) run.step(1f / TICKS_PER_SECOND)
        val interceptedAt = run.tick
        assertFalse(run.shieldReady)
        assertEquals(8, run.hearts)
        run.steer(-.8f)
        while (run.tick < interceptedAt + 6 * TICKS_PER_SECOND - 1) run.step(1f / TICKS_PER_SECOND)
        assertFalse(run.shieldReady)
        run.step(1f / TICKS_PER_SECOND)
        assertTrue(run.shieldReady)
    }

    @Test fun freezingAHitSurvivorReducesItsSpeedForOneSecond() {
        val build = DefenseBuild().apply { apply(DefenseReward(DefenseUpgrade.ICE, 2)) }
        val run = DefenseRun(1, waves = listOf(DefenseWave(
            listOf(DefenseSpawn(0, DefenseEnemy.SCOUT, 0f, 100)),
        )), build = build)
        while (run.impacts.isEmpty() && run.tick < 2 * TICKS_PER_SECOND) run.step(1f / TICKS_PER_SECOND)
        val target = run.targets.single()
        assertEquals(7f, target.speedAt(run.tick), .001f)
        assertTrue(target.frozen(run.tick + TICKS_PER_SECOND - 1))
        assertFalse(target.frozen(run.tick + TICKS_PER_SECOND))
    }

    @Test fun shockwaveHasAOneSecondCooldownAndDamagesNeighbors() {
        val build = DefenseBuild().apply { apply(DefenseReward(DefenseUpgrade.SHOCKWAVE, 1)) }
        val run = DefenseRun(1, waves = listOf(DefenseWave(
            List(8) { DefenseSpawn(0, DefenseEnemy.SCOUT, 0f, 1) } +
                DefenseSpawn(0, DefenseEnemy.SCOUT, .22f, 5) +
                DefenseSpawn(0, DefenseEnemy.RUNNER, .61f, 1),
        )), build = build)
        while (run.pulses.isEmpty() && run.tick < 2 * TICKS_PER_SECOND) run.step(1f / TICKS_PER_SECOND)
        assertEquals(400, run.targets.single { it.x == .22f }.combat.hp)
        assertEquals(8, run.kills)
        val firstPulse = run.tick
        run.steer(.61f)
        while (run.kills < 9 && run.tick < firstPulse + TICKS_PER_SECOND - 1) run.step(1f / TICKS_PER_SECOND)
        assertEquals(9, run.kills)
        assertTrue(run.pulses.none { it.tick > firstPulse })
    }

    @Test fun levelThreeLightningJumpsToThreeDistinctEnemiesAndDropsAnEliteChest() {
        val build = DefenseBuild().apply {
            apply(DefenseReward(DefenseUpgrade.LIGHTNING, 2))
            apply(DefenseReward(DefenseUpgrade.LIGHTNING, 1))
        }
        val run = DefenseRun(seed = 1, build = build, waves = listOf(DefenseWave(
            enemies = listOf(
                DefenseSpawn(3, DefenseEnemy.SCOUT, 0f, 1),
                DefenseSpawn(3, DefenseEnemy.ELITE, .23f, 3),
                DefenseSpawn(3, DefenseEnemy.SCOUT, .37f, 3),
                DefenseSpawn(3, DefenseEnemy.SCOUT, .54f, 3),
                DefenseSpawn(3, DefenseEnemy.SCOUT, -.33f, 3),
            ),
        )))
        repeat(260) {
            if (run.arcs.isEmpty()) run.step(1f / 60)
        }
        assertEquals(3, run.lightning)
        assertEquals(listOf(.23f, .37f, .54f), run.arcs.map { it.toLane })
        assertEquals(4, run.kills)
        assertEquals(1, run.chests.size)
    }

    @Test fun launchesOnePersistentTrackAndFreezesOnPause() {
        val run = DefenseRun(seed = 1)
        advance(run, .4f)
        assertEquals(1, run.squad)
        assertTrue(run.bullets.isNotEmpty())
        assertTrue(run.bullets.all { it.lane == 0f })
        val tick = run.tick
        val remaining = run.secondsLeft
        val shots = run.bullets.map { it.position }
        run.pause()
        advance(run, 1f)
        assertEquals(tick, run.tick)
        assertEquals(remaining, run.secondsLeft)
        assertEquals(shots, run.bullets.map { it.position })
        run.resume()
        run.steer(.7f)
        advance(run, .4f)
        assertTrue(run.bullets.any { it.lane > .5f })
    }

    @Test fun eliteDropsAChoiceThatPausesAndOnlyOneUpgradeIsApplied() {
        val run = DefenseRun(seed = 5, waves = listOf(
            DefenseWave(listOf(DefenseSpawn(0, DefenseEnemy.ELITE, 0f, 1))),
        ))
        advance(run, 10f)
        assertEquals(DefensePhase.CHOOSING, run.phase)
        assertEquals(3, run.choices.distinct().size)
        val tick = run.tick
        val remaining = run.secondsLeft
        val choices = run.choices
        advance(run, 1f)
        assertEquals(tick, run.tick)
        assertEquals(remaining, run.secondsLeft)
        assertFalse(run.choose(choices.first().copy(amount = 99)))
        assertEquals(choices, run.choices)
        assertTrue(run.choose(choices.first()))
        assertFalse(run.choose(choices.first()))
        assertEquals(DefensePhase.RUNNING, run.phase)
    }

    @Test fun enemiesTakeHeartsWhenTheyCrossTheLine() {
        val run = DefenseRun(seed = 1, waves = listOf(DefenseWave(
            List(8) { DefenseSpawn(0, DefenseEnemy.SCOUT, .85f, 2) },
        )))
        advance(run, 11f)
        assertEquals(0, run.hearts)
        assertEquals(0, run.kills)
        assertEquals(DefensePhase.LOST, run.phase)
    }

    @Test fun aPartiallyChargedGatePaysOnceAtTheLine() {
        val build = DefenseBuild()
        val run = DefenseRun(seed = 1, waves = listOf(DefenseWave(emptyList(),
            listOf(DefenseGateSpawn(0, 0f, DefenseGate.DAMAGE)),
        )), build = build)
        advance(run, 2f)
        val gate = run.targets.single()
        val reward = gate.gate!!.reward
        assertTrue(reward in 1 until DefenseGate.DAMAGE.cap)
        assertTrue(run.bullets.any { it.position > gate.depth + 1f })
        assertEquals(100, build.damage)
        run.steer(.8f)
        advance(run, 10f)
        assertTrue(build.damage in (100 + reward) until 300)
        assertTrue(run.targets.isEmpty())
        val collected = build.damage
        advance(run, 2f)
        assertEquals(collected, build.damage)
        assertEquals(0, run.kills)
    }

    @Test fun fullyChargedGatesPayAndDisappearBeforeReachingTheLine() {
        for (kind in DefenseGate.entries) {
            val build = DefenseBuild()
            val run = DefenseRun(1, waves = listOf(DefenseWave(emptyList(),
                listOf(DefenseGateSpawn(0, 0f, kind)),
            )), build = build)
            advance(run, 5f)
            assertTrue(run.targets.isEmpty())
            assertEquals(if (kind == DefenseGate.DAMAGE) 300 else 100, build.damage)
            assertEquals(if (kind == DefenseGate.DRONE) 2 else 1, build.squad)
            assertEquals("${kind.label} +${formatDefensePoints(kind.cap)}", run.lastUpgrade)
            advance(run, 10f)
            assertEquals(if (kind == DefenseGate.DAMAGE) 300 else 100, build.damage)
            assertEquals(if (kind == DefenseGate.DRONE) 2 else 1, build.squad)
        }
    }

    @Test fun aGateChargesAndLeavesTheEntireEnemyHitBudgetAvailable() {
        for (pierce in 0..2) {
            val build = DefenseBuild()
            if (pierce > 0) build.apply(DefenseReward(DefenseUpgrade.PIERCE, pierce))
            val run = DefenseRun(1, waves = listOf(DefenseWave(
                List(4) { DefenseSpawn(0, DefenseEnemy.SCOUT, 0f, 1) },
                listOf(DefenseGateSpawn(0, 0f, DefenseGate.DAMAGE)),
            )), build = build)
            while (run.kills == 0 && run.tick < 2 * TICKS_PER_SECOND) run.step(1f / TICKS_PER_SECOND)
            assertEquals(pierce + 1, run.kills)
            assertTrue(run.targets.first { it.gate != null }.gate!!.reward > 0)
        }
    }

    @Test fun winningTheFinalBossAndRestartingResetTheBuild() {
        val waves = listOf(DefenseWave(listOf(DefenseSpawn(0, DefenseEnemy.BOSS, 0f, 2))))
        val run = DefenseRun(seed = 1, waves = waves)
        advance(run, 34f)
        assertEquals(DefensePhase.WON, run.phase)
        assertEquals(1, run.wavesCleared)
        val fresh = DefenseRun(seed = 2, waves = waves)
        assertEquals(1, fresh.squad)
        assertEquals(1, fresh.damage)
        assertEquals(8, fresh.hearts)
        assertEquals(180, fresh.secondsLeft)
        assertEquals(0, fresh.lightning)
        assertEquals(0, fresh.tick)
    }

    @Test fun campaignHasEightDeterministicWavesWithASeededVariation() {
        val first = defenseWaves(4, DefenseStage.OUTPOST, 100)
        assertEquals(8, first.size)
        assertEquals(first, defenseWaves(4, DefenseStage.OUTPOST, 100))
        assertTrue(first != defenseWaves(5, DefenseStage.OUTPOST, 100))
        assertTrue(first != defenseWaves(4, DefenseStage.JUNCTION, 100))
        assertTrue(first.all { it.gates.map { gate -> gate.second } == listOf(3, 10) })
        assertEquals(1, first.last().enemies.count { it.enemy == DefenseEnemy.BOSS })
        assertEquals(0, first.last().enemies.single { it.enemy == DefenseEnemy.BOSS }.second)
    }

    @Test fun fullCampaignCanBeWonAcrossSeedsAndFrameRates() {
        val priorities = listOf(DefenseUpgrade.DRONE, DefenseUpgrade.DAMAGE, DefenseUpgrade.PIERCE,
            DefenseUpgrade.LIGHTNING, DefenseUpgrade.RATE, DefenseUpgrade.SHOCKWAVE, DefenseUpgrade.BURN,
            DefenseUpgrade.REPAIR, DefenseUpgrade.ARMOR, DefenseUpgrade.INTERCEPT, DefenseUpgrade.ICE, DefenseUpgrade.PET)
        for ((index, fixture) in listOf(1 to 30, 3 to 60, 7 to 120).withIndex()) {
            val (seed, fps) = fixture
            val run = DefenseRun(seed, DefenseStage.entries[index])
            for (frame in 0 until fps * (DEFENSE_SECONDS + 1)) {
                if (run.phase == DefensePhase.CHOOSING) {
                    assertTrue(run.choose(run.choices.minBy { priorities.indexOf(it.upgrade) }))
                }
                if (run.phase != DefensePhase.RUNNING) break
                val threatLane = run.bolts.firstOrNull { it.depth < 16f && abs(it.aimLane - run.lane) < .18f }?.aimLane
                val target = run.targets.filter { it.combat.hp > 0 }.minByOrNull {
                    when {
                        it.gate != null -> if (it.gate.reward == it.gate.kind.cap) 100f else
                            it.depth / 4.5f + if (it.gate.kind == DefenseGate.DRONE && run.squad < 4) .0f else 3f
                        it.enemy == DefenseEnemy.BOSS -> 6f
                        else -> it.depth / it.enemy!!.speed
                    } + abs(it.x - run.lane) * 2f
                }
                if (threatLane != null) {
                    run.steer(threatLane + if (threatLane > .5f) -.34f else .34f)
                } else if (target != null) {
                    run.steer(target.x)
                }
                run.step(1f / fps)
            }
            assertEquals("seed $seed at $fps FPS, wave ${run.wave}, time ${run.seconds}, hearts ${run.hearts}, " +
                "damage ${run.damage}, squad ${run.squad}, pierce ${run.pierce}, kills ${run.kills}, " +
                "boss hp ${run.targets.firstOrNull { it.enemy == DefenseEnemy.BOSS }?.combat?.hp}",
                DefensePhase.WON, run.phase)
            assertEquals(8, run.wavesCleared)
            assertTrue(run.seconds in 140..DEFENSE_SECONDS)
        }
    }

    private fun advance(run: DefenseRun, seconds: Float, fps: Int = 60) {
        repeat((seconds * fps).toInt()) { run.step(1f / fps) }
    }
}
