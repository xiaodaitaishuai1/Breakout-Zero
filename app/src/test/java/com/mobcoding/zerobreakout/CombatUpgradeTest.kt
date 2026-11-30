package com.mobcoding.zerobreakout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CombatUpgradeTest {
    @Test fun emptyRoadUsesOneFixedTrackPerDroneAndKeepsFiringAfterTurning() {
        val run = runWith(at(3, Gate(1)), at(8, Gate(-1)))
        advance(run, .21f)
        val first = run.bullets.single()
        val firstPosition = first.position
        assertEquals(1, first.damage)

        advance(run, .20f)
        assertEquals(2, run.squad)
        assertEquals(1, run.damage)
        assertEquals(3, run.bullets.size)
        assertEquals(2, run.bullets.drop(1).map { it.lane }.distinct().size)
        assertTrue(first.position > firstPosition)

        run.steer(.54f)
        advance(run, .20f)
        assertEquals(0f, first.lane, 0f)
        assertTrue(run.bullets.takeLast(2).all { it.lane > .3f })
        advance(run, .55f)
        assertFalse(first in run.bullets)
        run.steer(0f)
        advance(run, .4f)
        assertTrue(run.bullets.isNotEmpty())
    }

    @Test fun losingADroneShrinksTheNextVolley() {
        val run = runWith(at(1, Gate(1)), at(5, Gate(-1)))
        advance(run, .41f)
        assertEquals(2, run.bullets.count { it.startAt == 4f })
        advance(run, .20f)
        assertEquals(1, run.squad)
        assertEquals(1, run.bullets.count { it.startAt == 6f })
    }

    @Test fun pauseFreezesBulletsAndOngoingBurn() {
        val run = runWith(at(1, gate(GateStat.BURN)), at(21, Block(50)))
        advance(run, .455f)
        val target = run.rows.last().targets.single()
        val shot = run.bullets.last()
        assertEquals(49, target.hp)
        val position = shot.position
        run.pause()
        advance(run, 1f)
        assertEquals(49, target.hp)
        assertEquals(position, shot.position, 0f)
        run.resume()
        advance(run, .18f)
        assertEquals(48, target.hp)
    }

    @Test fun penetrationHitsTheNextCollinearTargetOnceAndStopsAtItsLimit() {
        val run = runWith(
            at(1, gate(GateStat.PIERCE)),
            at(12, Block(10)), at(15, Block(10), .54f), at(17, Block(10)), at(19, Block(10)),
        )
        advance(run, .395f)
        assertEquals(listOf(9, 10, 9, 10), run.rows.drop(1).map { it.targets.single().hp })
    }

    @Test fun destroyingACratePaysOneReinforcementAndSubsequentBulletsPass() {
        val run = runWith(at(1, Gate(1)), at(12, Block(1, reinforces = true)), at(17, Block(20)))
        advance(run, .395f)
        assertEquals(3, run.squad)
        assertEquals(1, run.destroyed)
        assertEquals(1, run.effects.count { it.kind == EffectKind.BREAK })
        assertEquals(19, run.rows.last().targets.single().hp)
    }

    @Test fun rangeAllowsAnEarlierVolleyToReachTheSameCrate() {
        val crate = at(52, Block(50))
        val basic = runWith(crate)
        val ranged = runWith(at(1, gate(GateStat.RANGE, 4)), crate)
        listOf(basic, ranged).forEach { advance(it, .94f) }
        assertEquals(50, basic.rows.last().targets.single().hp)
        assertEquals(49, ranged.rows.last().targets.single().hp)
    }

    @Test fun gatesClampStatsAndOnlyReportWhatTheyGrant() {
        val run = runWith(
            at(1, gate(GateStat.DAMAGE, 2)),
            at(2, gate(GateStat.FIRE_RATE, 6)), at(3, gate(GateStat.FIRE_RATE, 3)),
            at(4, gate(GateStat.RANGE, 20)), at(5, gate(GateStat.SHIELD, 4)),
            at(6, gate(GateStat.PIERCE, 3)), at(7, gate(GateStat.BURN, 4)), at(8, gate(GateStat.ARMOR, 4)),
        )
        advance(run, .9f)
        assertEquals(listOf(1, 3, 12, 16, 3, 2, 3, 3),
            listOf(run.squad, run.damage, run.fireRate, run.rangeBonus, run.shields, run.pierce, run.burn, run.armor))
        assertEquals(listOf(6, 1), run.effects.filter { it.stat == GateStat.FIRE_RATE }.map { it.amount })
        assertTrue(run.bullets.size > runWith().also { advance(it, .9f) }.bullets.size)
    }

    @Test fun stayingInTheMiddleMissesBothGates() {
        val run = runWith(Spawn(5f, listOf(
            Obstacle(-.54f, gate(GateStat.DAMAGE, 4)), Obstacle(.54f, gate(GateStat.PIERCE)),
        )))
        advance(run, 1f)
        assertEquals(1, run.damage)
        assertEquals(0, run.pierce)
        assertTrue(run.effects.isEmpty())
    }

    @Test fun shieldsAbsorbCollisionsButNumberGatesStillApply() {
        val run = runWith(
            at(1, Gate(1)), at(2, Gate(1)), at(3, gate(GateStat.SHIELD, 2)), at(4, Gate(-1)),
            at(5, Hazard(7)), at(6, Block(500)), at(7, Hazard(1)),
        )
        advance(run, .44f)
        assertEquals(2, run.squad)
        assertEquals(2, run.shields)
        advance(run, .22f)
        assertEquals(2, run.squad)
        assertEquals(0, run.shields)
        advance(run, .12f)
        assertEquals(1, run.squad)
    }

    @Test fun burningKeepsItsTickCadenceAndArmorOnlyAffectsLaterDirectHits() {
        val run = runWith(
            at(1, gate(GateStat.BURN, 2)), at(1.5f, gate(GateStat.ARMOR, 3)), at(40, Block(100)),
        )
        val target = run.rows.last().targets.single()
        advance(run, .69f)
        assertEquals(99, target.hp)
        advance(run, .2f)
        assertEquals(95, target.hp)
        advance(run, .4f)
        assertEquals(85, target.hp)
        run.steer(.54f)
        advance(run, 2.4f)
        assertEquals(0, target.combat!!.burnLevel(run.tick))
        assertTrue(target.combat!!.armorLevel(run.tick) > 0)
    }

    @Test fun burnCanFinishAReinforcementCrateAfterTheFormationPassesIt() {
        val run = runWith(at(1, gate(GateStat.BURN)), at(6, Block(2, reinforces = true)))
        advance(run, .3f)
        val crate = run.rows.last().targets.single()
        assertEquals(1, crate.hp)
        run.steer(.8f)
        advance(run, .5f)
        assertTrue(crate.cleared)
        assertEquals(2, run.squad)
        assertEquals(1, run.destroyed)
    }

    @Test fun rescueDogMarksNextHitAndRespectsCooldownAndStrongerArmor() {
        val run = runWith(
            at(1, gate(GateStat.PIERCE)), at(2, gate(GateStat.ARMOR, 2)),
            at(14, RescuePod(1)), at(22, Block(13)), at(65, Block(300)),
        )
        advance(run, .39f)
        assertTrue(run.hasPet)
        assertEquals(0, run.effects.count { it.kind == EffectKind.PET_MARK })
        advance(run, .09f)
        assertEquals(2, run.rows[3].targets.single().combat!!.armorLevel(run.tick))
        assertEquals(1, run.effects.count { it.kind == EffectKind.PET_MARK })
        advance(run, 2.3f)
        assertEquals(0, run.effects.count { it.kind == EffectKind.PET_MARK })
        advance(run, 1.2f)
        assertEquals(1, run.effects.count { it.kind == EffectKind.PET_MARK })

        val fresh = Run(run.stage, run.mode)
        assertFalse(fresh.hasPet)
        assertTrue(fresh.bullets.isEmpty())
        assertEquals(listOf(1, 1, 5, 0, 0, 0, 0, 0),
            listOf(fresh.squad, fresh.damage, fresh.fireRate, fresh.rangeBonus, fresh.shields,
                fresh.pierce, fresh.burn, fresh.armor))
    }

    @Test fun bothBulletStatusesApplyToTheBoss() {
        val run = runWith(at(1, gate(GateStat.BURN)), at(2, gate(GateStat.ARMOR)))
        advance(run, 12.5f)
        assertTrue(run.boss.burnLevel(run.tick) > 0)
        assertTrue(run.boss.armorLevel(run.tick) > 0)
        assertTrue(run.bossHp < run.bossMaxHp - 10)
    }

    private fun runWith(vararg rows: Spawn) =
        Run(Stage("测试", "", 100f, 10f, rows.toList(), 1000))

    private fun at(distance: Int, item: Item, lane: Float = 0f) = at(distance.toFloat(), item, lane)

    private fun at(distance: Float, item: Item, lane: Float = 0f) =
        Spawn(distance, listOf(Obstacle(lane, item)))

    private fun gate(stat: GateStat, value: Int = 1) = Gate(value, stat)

    private fun advance(run: Run, seconds: Float) {
        repeat((seconds * 120).toInt()) { run.step(1f / 120) }
    }
}
