package com.mobcoding.zerobreakout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunTest {
    @Test fun everyModeStartsWithOneDrone() {
        for (stage in stages) {
            for (mode in PlayMode.entries) {
                assertEquals("${stage.name} in ${mode.label}", 1, Run(stage, mode).squad)
            }
        }
    }

    @Test fun theFiveStagesHaveProgressivelyMoreRows() {
        assertEquals(listOf(7, 9, 11, 13, 15), stages.map { it.rows.size })
    }

    @Test fun choosesOneGateEvenAtHighSpeed() {
        val route = Stage("测试", "", 80f, 30f, listOf(
            Spawn(4f, listOf(Obstacle(-.5f, Gate(1, GateStat.DAMAGE)), Obstacle(.5f, Gate(1))))
        ), 20)
        val engine = Run(route)
        engine.steer(.8f)
        repeat(60) { engine.step(1f / 60) }
        assertEquals(2, engine.squad)
        assertEquals(1, engine.damage)
        assertEquals(1, engine.effects.count { it.kind == EffectKind.BOOST })
    }

    @Test fun holdingOneLaneAutomaticallyDestroysBarricades() {
        val route = Stage("测试", "", 90f, 12f, listOf(
            Spawn(29f, listOf(Obstacle(0f, Block(9, reinforces = true))))
        ), 30)
        val engine = Run(route)
        repeat(170) { engine.step(1f / 60) }
        assertEquals(2, engine.squad)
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

}
