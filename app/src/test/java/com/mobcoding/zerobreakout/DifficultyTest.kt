package com.mobcoding.zerobreakout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DifficultyTest {
    private val routes = listOf(
        "LLLLRLR", "RLRLRLRLR", "LRLRLLRRLLR", "RLLLRRLLRRRLL", "LLRRLLRLLRRLLLR",
    )
    private val keyUpgrade = listOf(1, 5, 7, 7, 8)
    private val smallGain = listOf(6, 8, 10, 11, 14)
    private val twoMisses = listOf(setOf(2, 6), setOf(7, 8), setOf(8, 10), setOf(2, 11), setOf(13, 14))

    @Test fun pureNeedsOneBoostAndThenCanFinishWithoutInput() {
        for (fps in frameRates) {
            for (index in stages.indices) {
                val idle = play(index, PlayMode.PURE, fps, skipped = routes[index].indices.toSet())
                assertStoppedAtBoss(idle, "${idle.stage.name} without input at $fps FPS")
                val firstGate = play(index, PlayMode.PURE, fps, skipped = (1 until routes[index].length).toSet())
                assertWon(firstGate, "${firstGate.stage.name} first gate at $fps FPS")
            }
        }
    }

    @Test fun normalAllowsASmallMissButNeedsTheKeyUpgrade() {
        for (fps in frameRates) {
            for (index in stages.indices) {
                val label = "${stages[index].name} at $fps FPS"
                assertWon(play(index, PlayMode.NORMAL, fps), label)
                assertWon(play(index, PlayMode.NORMAL, fps, skipped = setOf(smallGain[index])), "$label small miss")
                assertStoppedAtBoss(play(index, PlayMode.NORMAL, fps, skipped = setOf(keyUpgrade[index])), "$label key miss")
            }
        }
    }

    @Test fun hardNeedsPreciseSteeringAndKeyGainsAtDifferentFrameRates() {
        for (fps in frameRates) {
            for (index in stages.indices) {
                val label = "${stages[index].name} at $fps FPS"
                assertWon(play(index, PlayMode.HARD, fps), label)
                assertStoppedAtBoss(play(index, PlayMode.HARD, fps, setOf(keyUpgrade[index])), "$label key miss")
                assertStoppedAtBoss(play(index, PlayMode.HARD, fps, twoMisses[index]), "$label two misses")
                assertStoppedAtBoss(play(index, PlayMode.HARD, fps, bossLane = .20f), "$label misaligned")
            }
        }
    }

    @Test fun authoredRoutesBuildTheFormationGradually() {
        for (index in stages.indices) {
            val stage = stages[index]
            val expansions = stage.rows.flatMap { row -> row.items.map { it.item } }
                .count { it is Gate && it.stat == GateStat.SQUAD && it.value > 0 || it is Block && it.reinforces }
            assertTrue(stage.name, expansions <= 5)
            val squadAfterRow = mutableListOf<Int>()
            val run = play(index, PlayMode.NORMAL, squadAfterRow = squadAfterRow)
            assertWon(run, stage.name)
            assertTrue("${stage.name} $squadAfterRow", squadAfterRow[1] in 1..2)
            assertTrue("${stage.name} $squadAfterRow", squadAfterRow[(stage.rows.size - 1) / 2] in 3..4)
            assertTrue("${stage.name} $squadAfterRow", run.squad in 4..6)
            if (index >= 3) assertTrue(stage.name, run.hasPet)
        }
    }

    private fun assertWon(run: Run, label: String) {
        assertEquals("$label (boss HP ${run.bossHp}/${run.bossMaxHp}, distance ${run.distance})",
            Phase.WON, run.phase)
    }

    private fun assertStoppedAtBoss(run: Run, label: String) {
        assertEquals("$label (boss HP ${run.bossHp}/${run.bossMaxHp}, distance ${run.distance})",
            Phase.LOST, run.phase)
        assertTrue(label, run.distance >= run.bossAt && run.bossHp > 0)
    }

    private val frameRates = listOf(30, 60, 120)

    private fun play(
        index: Int,
        mode: PlayMode,
        fps: Int = 60,
        skipped: Set<Int> = emptySet(),
        bossLane: Float = 0f,
        squadAfterRow: MutableList<Int>? = null,
    ): Run {
        val stage = stages[index]
        val run = Run(stage, mode)
        val route = routes[index]
        require(stage.rows.size == route.length)
        var lastLane = 0f
        repeat(fps * 60) {
            if (run.phase != Phase.RUNNING) return run
            val next = stage.rows.indexOfFirst { it.at > run.distance }
            val lane = when {
                next < 0 -> bossLane
                next in skipped -> 0f
                route[next] == 'L' -> stage.rows[next].items.first().lane
                else -> stage.rows[next].items.last().lane
            }
            if (lane != lastLane) {
                run.steer(lane)
                lastLane = lane
            }
            run.step(1f / fps)
            if (squadAfterRow != null && next >= 0 && run.distance >= stage.rows[next].at) {
                squadAfterRow.add(run.squad)
            }
        }
        return run
    }
}
