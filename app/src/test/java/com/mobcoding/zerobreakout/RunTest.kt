package com.mobcoding.zerobreakout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunTest {
    @Test fun choosesOneGateEvenAtHighSpeed() {
        val route = Stage("测试", "", 80f, 30f, listOf(
            Spawn(4f, listOf(Obstacle(-.5f, Gate(GateOp.ADD, 6)), Obstacle(.5f, Gate(GateOp.MULTIPLY, 2))))
        ), 20)
        val engine = Run(route)
        engine.steer(.8f)
        repeat(60) { engine.step(1f / 60) }
        assertEquals(6, engine.squad)
        assertEquals(1, engine.effects.count { it.kind == EffectKind.BOOST })
    }

    @Test fun holdingOneLaneAutomaticallyDestroysBarricades() {
        val route = Stage("测试", "", 90f, 12f, listOf(
            Spawn(22f, listOf(Obstacle(0f, Block(9, 4))))
        ), 30)
        val engine = Run(route)
        repeat(170) { engine.step(1f / 60) }
        assertEquals(7, engine.squad)
        assertEquals(1, engine.destroyed)
    }

    @Test fun pauseFreezesAndBossCanBeDefeated() {
        val route = Stage("测试", "", 10f, 10f, emptyList(), 15)
        val engine = Run(route)
        engine.pause()
        repeat(240) { engine.step(1f / 60) }
        assertEquals(0f, engine.distance, 0f)
        engine.resume()
        repeat(500) { engine.step(1f / 60) }
        assertEquals(Phase.WON, engine.phase)
        assertEquals(0, engine.bossHp)
    }

    @Test fun bossThatSurvivesToContactEndsTheRun() {
        val engine = Run(Stage("测试", "", 1f, 10f, emptyList(), 10000))
        repeat(1200) { engine.step(1f / 60) }
        assertEquals(Phase.LOST, engine.phase)
        assertEquals(0, engine.squad)
    }

    @Test fun eachStageIsPlayableOnAtLeastOneRoute() {
        assertEquals(5, stages.size)
        for (stage in stages) {
            val engine = Run(stage)
            repeat(4200) {
                val row = stage.rows.firstOrNull { it.at > engine.distance - .001f }
                val best = row?.items?.maxByOrNull { entry ->
                    when (val item = entry.item) {
                        is Gate -> item.apply(engine.squad) - engine.squad
                        is Block -> item.reward
                        is Hazard -> -item.loss
                    }
                }
                engine.steer(best?.lane ?: 0f)
                engine.step(1f / 60)
            }
            assertEquals(stage.name, Phase.WON, engine.phase)
            assertFalse(stage.rows.isEmpty())
            assertTrue(engine.squad > 0)
        }
    }
}
