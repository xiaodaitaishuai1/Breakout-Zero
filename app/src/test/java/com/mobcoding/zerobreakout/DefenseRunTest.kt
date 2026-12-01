package com.mobcoding.zerobreakout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DefenseRunTest {
    @Test fun aLivingBossCausesTimeoutAtThreeMinutesAtEveryFrameRate() {
        for (fps in listOf(30, 60, 120)) {
            val boss = DefenseSpawn(0, DefenseEnemy.BOSS, 0f, 1000)
            val waves = List(7) { DefenseWave(emptyList()) } + DefenseWave(listOf(boss))
            val run = DefenseRun(seed = 1, waves = waves)
            advance(run, 140f, fps)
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
        val cards = listOf(
            DefenseCardSpawn(0, 0f, DefenseUpgrade.RATE, 1),
            DefenseCardSpawn(172, 0f, DefenseUpgrade.RATE, 12),
        )
        val run = DefenseRun(seed = 1, waves = listOf(DefenseWave(
            enemies = listOf(DefenseSpawn(178, DefenseEnemy.BOSS, -.3f, 15)),
            cards = cards,
        )))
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
        val run = DefenseRun(seed = 1, waves = listOf(DefenseWave(
            enemies = listOf(
                DefenseSpawn(1, DefenseEnemy.SCOUT, .13f, 1),
                DefenseSpawn(1, DefenseEnemy.RUNNER, .13f, 1),
            ),
            cards = listOf(DefenseCardSpawn(0, 0f, DefenseUpgrade.PIERCE, 1)),
        )))
        advance(run, 2.2f)
        assertEquals(2, run.kills)
        val hits = run.impacts.filter { it.lane == .13f }
        assertEquals(2, hits.size)
        assertTrue(hits[0].depth < hits[1].depth)
        assertTrue(hits.last().tick - hits.first().tick < TICKS_PER_SECOND / 5)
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

    @Test fun levelThreeLightningJumpsToThreeDistinctEnemiesAndDropsAnEliteChest() {
        val run = DefenseRun(seed = 1, waves = listOf(DefenseWave(
            enemies = listOf(
                DefenseSpawn(3, DefenseEnemy.SCOUT, 0f, 1),
                DefenseSpawn(3, DefenseEnemy.ELITE, .23f, 3),
                DefenseSpawn(3, DefenseEnemy.SCOUT, .37f, 3),
                DefenseSpawn(3, DefenseEnemy.SCOUT, .54f, 3),
                DefenseSpawn(3, DefenseEnemy.SCOUT, -.33f, 3),
            ),
            cards = (0..3).map { DefenseCardSpawn(it, 0f, DefenseUpgrade.LIGHTNING, 1) },
        )))
        repeat(260) {
            if (run.arcs.isEmpty()) run.step(1f / 60)
        }
        assertEquals(3, run.lightning)
        assertEquals(listOf(.23f, .37f, .54f), run.arcs.map { it.toLane })
        assertEquals(4, run.kills)
        assertEquals(1, run.chests.size)
        assertFalse(run.targets.any { it.upgrade == DefenseUpgrade.LIGHTNING })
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
        assertFalse(run.choose(DefenseUpgrade.PET))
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

    @Test fun shootingAFieldCardChargesAndGrantsTheShownUpgrade() {
        val run = DefenseRun(seed = 1, waves = listOf(DefenseWave(emptyList(),
            listOf(DefenseCardSpawn(0, 0f, DefenseUpgrade.DAMAGE, 2)),
        )))
        advance(run, 1f)
        assertEquals(2, run.damage)
        assertEquals(1, run.cardsCollected)
        assertEquals(0, run.kills)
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
        val first = defenseWaves(4)
        assertEquals(8, first.size)
        assertEquals(first, defenseWaves(4))
        assertTrue(first != defenseWaves(5))
        assertTrue(first.first().enemies.any { it.enemy == DefenseEnemy.ELITE && it.second == 12 })
        assertEquals(listOf(18, 24, 24, 30, 36, 42, 48, 48), first.map { wave ->
            wave.enemies.count { it.enemy != DefenseEnemy.ELITE && it.enemy != DefenseEnemy.BOSS }
        })
        assertTrue(first.all { it.cards.map { card -> card.second } == listOf(3, 10) })
        assertEquals(1, first.last().enemies.count { it.enemy == DefenseEnemy.BOSS })
        assertEquals(listOf(0, 1, 1, 2, 2, 3, 3, 3), first.map { wave ->
            wave.enemies.count { it.enemy == DefenseEnemy.SHOOTER }
        })
        assertEquals(listOf(2, 4, 6), first.mapIndexedNotNull { index, wave ->
            (index + 1).takeIf { wave.cards.any { it.upgrade == DefenseUpgrade.LIGHTNING } }
        })
    }

    @Test fun fullCampaignCanBeWonAcrossSeedsAndFrameRates() {
        val priorities = listOf(DefenseUpgrade.DRONE, DefenseUpgrade.DAMAGE, DefenseUpgrade.LIGHTNING,
            DefenseUpgrade.RATE, DefenseUpgrade.PIERCE, DefenseUpgrade.ARMOR, DefenseUpgrade.BURN,
            DefenseUpgrade.REPAIR, DefenseUpgrade.PET)
        for ((seed, fps) in listOf(1 to 30, 3 to 60, 7 to 120)) {
            val run = DefenseRun(seed)
            for (frame in 0 until fps * (DEFENSE_SECONDS + 1)) {
                if (run.phase == DefensePhase.CHOOSING) {
                    assertTrue(run.choose(priorities.first { it in run.choices }))
                }
                if (run.phase != DefensePhase.RUNNING) break
                val threatLane = run.bolts.firstOrNull { it.depth < 16f && abs(it.aimLane - run.lane) < .18f }?.aimLane
                val target = run.targets.filter { it.combat.hp > 0 }.minByOrNull {
                    when {
                        it.upgrade != null -> it.depth / 5f - 9f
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
                if (run.wave <= 2) assertEquals(1, run.squad)
            }
            assertEquals("seed $seed at $fps FPS, wave ${run.wave}, time ${run.seconds}, hearts ${run.hearts}",
                DefensePhase.WON, run.phase)
            assertEquals(8, run.wavesCleared)
            assertTrue(run.seconds in 140..DEFENSE_SECONDS)
            assertTrue(run.squad in 4..6)
        }
    }

    private fun advance(run: DefenseRun, seconds: Float, fps: Int = 60) {
        repeat((seconds * fps).toInt()) { run.step(1f / fps) }
    }
}
