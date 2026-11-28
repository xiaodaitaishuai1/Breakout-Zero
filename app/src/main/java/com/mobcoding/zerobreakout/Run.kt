package com.mobcoding.zerobreakout

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class GateOp { ADD, MULTIPLY, SUBTRACT }
sealed interface Item
data class Gate(val operation: GateOp, val value: Int) : Item {
    fun apply(count: Int): Int = when (operation) {
        GateOp.ADD -> count + value
        GateOp.MULTIPLY -> count * value
        GateOp.SUBTRACT -> count - value
    }.coerceIn(0, 999)
    val label: String get() = when (operation) {
        GateOp.ADD -> "+$value"
        GateOp.MULTIPLY -> "×$value"
        GateOp.SUBTRACT -> "−$value"
    }
}
data class Block(val hp: Int, val reward: Int) : Item
data class Hazard(val loss: Int) : Item
data class Obstacle(val lane: Float, val item: Item)
data class Spawn(val at: Float, val items: List<Obstacle>)
data class Stage(val name: String, val description: String, val length: Float, val speed: Float,
                 val rows: List<Spawn>, val bossHealth: Int)
enum class Phase { RUNNING, PAUSED, WON, LOST }
enum class EffectKind { BOOST, DAMAGE, BREAK, SHOT }
data class Effect(val kind: EffectKind, val lane: Float, val at: Float, val amount: Int, val birth: Float)
class Target(val data: Obstacle) {
    var hp = (data.item as? Block)?.hp ?: 0
    var cleared = false
}
class TrackRow(val at: Float, val targets: List<Target>)

class Run(val stage: Stage) {
    val rows = stage.rows.map { TrackRow(it.at, it.items.map(::Target)) }
    val effects = mutableListOf<Effect>()
    var phase = Phase.RUNNING
        private set
    var squad = 3
        private set
    var lane = 0f
        private set
    var distance = 0f
        private set
    var time = 0f
        private set
    var destroyed = 0
        private set
    var bossHp = stage.bossHealth
        private set
    val bossAt = stage.length + 52f
    private var nextRow = 0
    private var fireTime = 0f
    private var targetLane = 0f

    fun steer(to: Float) { targetLane = to.coerceIn(-.91f, .91f) }
    fun pause() { if (phase == Phase.RUNNING) phase = Phase.PAUSED }
    fun resume() { if (phase == Phase.PAUSED) phase = Phase.RUNNING }

    fun step(seconds: Float) {
        if (phase != Phase.RUNNING || seconds <= 0f) return
        val dt = min(seconds, .05f)
        time += dt
        lane += (targetLane - lane) * min(1f, dt * 17)
        distance += stage.speed * dt
        effects.removeAll { time - it.birth > .9f }
        if (time >= fireTime) {
            fireTime = time + .19f
            fire()
        }
        while (nextRow < rows.size && rows[nextRow].at <= distance) {
            cross(rows[nextRow++])
            if (phase == Phase.LOST) return
        }
        if (distance >= bossAt && bossHp > 0) {
            squad = 0
            phase = Phase.LOST
        }
    }

    private fun cross(row: TrackRow) {
        val target = row.targets.filterNot { it.cleared }.minByOrNull { abs(it.data.lane - lane) } ?: return
        if (abs(target.data.lane - lane) > .49f) return
        val before = squad
        squad = when (val item = target.data.item) {
            is Gate -> item.apply(squad)
            is Block -> max(0, squad - max(2, (target.hp + 3) / 4))
            is Hazard -> max(0, squad - item.loss)
        }
        val change = squad - before
        if (change != 0) emit(if (change > 0) EffectKind.BOOST else EffectKind.DAMAGE, target.data.lane, distance, change)
        if (squad == 0) phase = Phase.LOST
    }

    private fun fire() {
        val damage = (squad + 1) / 2
        for (index in nextRow until rows.size) {
            val row = rows[index]
            if (row.at - distance > 42f) break
            val target = row.targets.filter { it.data.item is Block && !it.cleared }
                .minByOrNull { abs(it.data.lane - lane) } ?: continue
            if (abs(target.data.lane - lane) > .37f) continue
            target.hp = max(0, target.hp - damage)
            emit(EffectKind.SHOT, target.data.lane, row.at)
            if (target.hp == 0) {
                target.cleared = true
                destroyed++
                val reward = (target.data.item as Block).reward
                val granted = min(999 - squad, reward)
                squad += granted
                emit(EffectKind.BREAK, target.data.lane, row.at, granted)
            }
            return
        }
        if (bossAt - distance in 0f..47f && abs(lane) <= .52f) {
            bossHp = max(0, bossHp - damage)
            emit(EffectKind.SHOT, 0f, bossAt)
            if (bossHp == 0) phase = Phase.WON
        }
    }

    private fun emit(kind: EffectKind, x: Float, at: Float, amount: Int = 0) {
        effects.add(Effect(kind, x, at, amount, time))
    }
}
