package com.mobcoding.zerobreakout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefenseRunTest {
    @Test fun launchesOnePersistentTrackAndFreezesOnPause() {
        val run = DefenseRun(seed = 1)
        advance(run, .4f)
        assertEquals(1, run.squad)
        assertTrue(run.bullets.isNotEmpty())
        assertTrue(run.bullets.all { it.lane == 0f })
        val tick = run.tick
        val shots = run.bullets.map { it.position }
        run.pause()
        advance(run, 1f)
        assertEquals(tick, run.tick)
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
        val choices = run.choices
        advance(run, 1f)
        assertEquals(tick, run.tick)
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
        assertEquals(0, fresh.tick)
    }

    @Test fun campaignHasEightDeterministicWavesWithASeededVariation() {
        val first = defenseWaves(4)
        assertEquals(8, first.size)
        assertEquals(first, defenseWaves(4))
        assertTrue(first != defenseWaves(5))
        assertTrue(first.first().enemies.any { it.enemy == DefenseEnemy.ELITE && it.second == 20 })
        assertEquals(1, first.last().enemies.count { it.enemy == DefenseEnemy.BOSS })
    }

    @Test fun fullCampaignCanBeWonAcrossSeedsAndFrameRates() {
        val priorities = listOf(DefenseUpgrade.DRONE, DefenseUpgrade.DAMAGE, DefenseUpgrade.RATE,
            DefenseUpgrade.PIERCE, DefenseUpgrade.REPAIR, DefenseUpgrade.ARMOR, DefenseUpgrade.BURN,
            DefenseUpgrade.RANGE, DefenseUpgrade.PET)
        for ((seed, fps) in listOf(1 to 30, 3 to 60, 7 to 120)) {
            val run = DefenseRun(seed)
            for (frame in 0 until fps * 310) {
                if (run.phase == DefensePhase.CHOOSING) {
                    assertTrue(run.choose(priorities.first { it in run.choices }))
                }
                if (run.phase != DefensePhase.RUNNING) break
                val target = run.targets.filter { it.combat.hp > 0 && it.depth <= 52f }.minByOrNull {
                    it.depth + when {
                        it.upgrade != null -> -14f
                        it.enemy == DefenseEnemy.BOSS -> 12f
                        else -> 0f
                    }
                }
                if (target != null) run.steer(target.x)
                run.step(1f / fps)
                if (run.wave <= 2) assertEquals(1, run.squad)
            }
            assertEquals("seed $seed at $fps FPS, wave ${run.wave}", DefensePhase.WON, run.phase)
            assertEquals(8, run.wavesCleared)
            assertTrue(run.seconds in 245..300)
            assertTrue(run.squad in 4..6)
        }
    }

    private fun advance(run: DefenseRun, seconds: Float, fps: Int = 60) {
        repeat((seconds * fps).toInt()) { run.step(1f / fps) }
    }
}
