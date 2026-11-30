package com.mobcoding.zerobreakout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CombatUpgradeTest {
    @Test fun upgradesStackAndReportOnlyTheAmountActuallyGranted() {
        val run = runWith(
            at(2, upgrade(GateStat.DAMAGE, 2)),
            at(4, upgrade(GateStat.FIRE_RATE, 6)),
            at(6, upgrade(GateStat.FIRE_RATE, 3)),
            at(8, upgrade(GateStat.RANGE, 20)),
            at(10, upgrade(GateStat.SHIELD, 4)),
            at(12, upgrade(GateStat.PROJECTILES, 1)),
            at(14, upgrade(GateStat.PROJECTILES, 1)),
            at(16, upgrade(GateStat.PROJECTILES, 1)),
        )
        advance(run, 1.65f)
        assertEquals(1, run.squad)
        assertEquals(3, run.damage)
        assertEquals(12, run.fireRate)
        assertEquals(16, run.rangeBonus)
        assertEquals(3, run.shields)
        assertEquals(3, run.projectiles)
        val projectileGains = run.effects.filter { it.stat == GateStat.PROJECTILES }
        assertEquals(listOf(1, 1), projectileGains.map { it.amount })

        val fresh = Run(run.stage, run.mode)
        assertEquals(listOf(1, 1, 5, 0, 0, 1),
            listOf(fresh.squad, fresh.damage, fresh.fireRate, fresh.rangeBonus, fresh.shields, fresh.projectiles))
    }

    @Test fun stayingInTheMiddleMissesBothGates() {
        val run = runWith(Spawn(5f, listOf(
            Obstacle(-.54f, upgrade(GateStat.DAMAGE, 4)),
            Obstacle(.54f, upgrade(GateStat.PROJECTILES, 2)),
        )))
        advance(run, 1f)
        assertEquals(1, run.damage)
        assertEquals(1, run.projectiles)
        assertTrue(run.effects.isEmpty())
    }

    @Test fun shieldsBlockOneCollisionEachAndNumberGatesStillApply() {
        val run = runWith(
            at(2, Gate(GateOp.ADD, 4)), at(4, upgrade(GateStat.SHIELD, 2)),
            at(6, Gate(GateOp.SUBTRACT, 1)), at(8, Hazard(7)),
            at(10, Block(500, 1)), at(12, Hazard(1)),
        )
        advance(run, .7f)
        assertEquals(4, run.squad)
        assertEquals(2, run.shields)
        advance(run, .35f)
        assertEquals(4, run.squad)
        assertEquals(0, run.shields)
        advance(run, .25f)
        assertEquals(3, run.squad)
    }

    @Test fun extraShotsFanOutToAnotherCrateThenFocusASingleCrate() {
        val run = runWith(
            at(2, upgrade(GateStat.PROJECTILES, 1)),
            at(4, upgrade(GateStat.DAMAGE, 2)),
            Spawn(49f, listOf(Obstacle(0f, Block(30, 5)), Obstacle(.54f, Block(3, 0)))),
        )
        advance(run, .83f)
        val (primary, secondary) = run.rows.last().targets
        assertEquals(27, primary.hp)
        assertTrue(secondary.cleared)
        advance(run, .2f)
        assertEquals(21, primary.hp)
        assertFalse(primary.cleared)
    }

    @Test fun rangeAndCadenceChangeWhenCratesTakeDamage() {
        val crate = at(48, Block(300, 1))
        val basic = runWith(crate)
        val ranged = runWith(at(2, upgrade(GateStat.RANGE, 4)), crate)
        val faster = runWith(at(2, upgrade(GateStat.RANGE, 4)), at(3, upgrade(GateStat.FIRE_RATE, 5)), crate)
        listOf(basic, ranged, faster).forEach { advance(it, .59f) }
        assertEquals(300, basic.rows.last().targets.single().hp)
        assertTrue(ranged.rows.last().targets.single().hp < 300)
        assertTrue(faster.rows.last().targets.single().hp < ranged.rows.last().targets.single().hp)
    }

    @Test fun allShootingUpgradesAlsoApplyToTheBoss() {
        val basic = runWith()
        val enhanced = runWith(
            at(2, upgrade(GateStat.RANGE, 4)),
            at(4, upgrade(GateStat.FIRE_RATE, 5)),
            at(6, upgrade(GateStat.DAMAGE, 2)),
            at(8, upgrade(GateStat.PROJECTILES, 1)),
        )
        listOf(basic, enhanced).forEach { advance(it, 10.4f) }
        assertEquals(basic.bossMaxHp, basic.bossHp)
        assertTrue(enhanced.bossMaxHp - enhanced.bossHp >= 12)
        assertEquals(0, (enhanced.bossMaxHp - enhanced.bossHp) % 6)
    }

    private fun runWith(vararg rows: Spawn) =
        Run(Stage("测试", "", 100f, 10f, rows.toList(), 1000))

    private fun at(distance: Int, item: Item) =
        Spawn(distance.toFloat(), listOf(Obstacle(0f, item)))

    private fun upgrade(stat: GateStat, value: Int) = Gate(GateOp.ADD, value, stat)

    private fun advance(run: Run, seconds: Float) {
        repeat((seconds * 120).toInt()) { run.step(1f / 120) }
    }
}
