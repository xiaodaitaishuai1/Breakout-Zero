package com.mobcoding.zerobreakout

import android.graphics.Canvas
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal val supplyColor = 0xff70ddff.toInt()
internal val treasureColor = 0xffffcf79.toInt()
internal val defenseThreatColor = 0xffff655e.toInt()
private val floorColor = 0xff142730.toInt()
private val fieldEdge = 0xff34515c.toInt()
private val runnerColor = 0xffffb575.toInt()
private val eliteColor = 0xffff81a9.toInt()
private val bossColor = 0xffef7e8e.toInt()
private val lightningColor = 0xff8ae9ff.toInt()

internal class DefenseField(private val pen: Drawing) {
    fun draw(c: Canvas, height: Float, top: Float, bottomInset: Float, run: DefenseRun?, ambient: Float) {
        val line = height - maxOf(104f, bottomInset + 91f)
        val upper = minOf(top, line - 190f)
        pen.gradient(c, 0f, height, 0xff0e1923.toInt(), 0xff20373d.toInt())
        pen.box(c, 16f, upper - 30f, 384f, line + 22f, 12f, floorColor, fieldEdge)
        for (index in 1..9) {
            val y = line - (line - upper) * index / 9
            pen.line(c, 17f, y, 383f, y, 1f, 0xff223d46.toInt())
        }
        for (column in 1..5) {
            val x = 16f + 368f * column / 6
            pen.line(c, x, upper - 20f, x, line, 1f, 0xff223d46.toInt())
        }
        pen.line(c, 18f, line, 382f, line, 2f, 0xfffe8278.toInt())
        for (index in 0..16) {
            val x = 22f + index * 22f
            pen.line(c, x, line + 5f, x + 6f, line + 5f, 2f, 0xff825b5c.toInt())
        }
        val fieldHeight = line - upper
        fun y(depth: Float) = line - (depth / DEFENSE_SPAWN_DEPTH) * fieldHeight
        if (run == null) {
            for (index in 0..6) {
                val x = 95f + index * 35f
                val enemyY = y(61f + if (index % 2 == 0) 12f else 7f)
                chassis(c, x, enemyY, 9f, if (index == 3) eliteColor else ember)
            }
            val x = x(.20f * sin(ambient * .65f))
            for (index in 1..4) {
                val depth = (ambient * 31f + index * 13) % 56f
                pen.line(c, x, y(depth) + 6f, x, y(depth) - 2f, 2.6f, lime)
            }
            drone(c, x, line + 17f, lime)
            return
        }
        for (bullet in run.bullets) {
            val color = when {
                bullet.burn > 0 -> GateStat.BURN.color
                bullet.armor > 0 -> GateStat.ARMOR.color
                bullet.hitsRemaining > 1 -> GateStat.PIERCE.color
                else -> lime
            }
            val head = y(bullet.position)
            val tailDepth = maxOf(0f, bullet.position - 3.2f)
            val headX = x(bullet.laneAt(bullet.position))
            pen.line(c, x(bullet.laneAt(tailDepth)), y(tailDepth), headX, head, 2.7f, color)
            pen.circle(c, headX, head, 1.6f, ink)
        }
        for (index in maxOf(0, run.breaks.size - 18) until run.breaks.size) {
            val broken = run.breaks[index]
            val progress = (run.tick - broken.tick) / DEFENSE_EFFECT_TICKS.toFloat()
            val color = faded(enemyColor(broken.enemy), 1f - progress)
            val x = x(broken.lane)
            val y = y(broken.depth)
            val big = broken.enemy.commander
            val sparks = if (big) 8 else 5
            val radius = 7f + progress * if (big) 42f else 23f
            pen.ring(c, x, y, radius, radius, if (big) 3f else 1.6f, color)
            for (spark in 0 until sparks) {
                val angle = spark * (6.2832f / sparks) + broken.tick % 7
                val dx = cos(angle)
                val dy = sin(angle)
                val distance = radius + 2f
                pen.line(c, x + dx * distance, y + dy * distance,
                    x + dx * (distance + 6f), y + dy * (distance + 6f), 2.4f, color)
            }
        }
        for (target in run.targets.asReversed()) {
            if (target.combat.hp <= 0) continue
            val x = x(target.x)
            val y = y(target.depth)
            val charge = target.gate
            if (charge != null) gate(c, x, y, charge) else enemy(c, x, y, target, run.tick)
        }
        for (chest in run.chests) {
            val age = 1f - (chest.opensAt - run.tick) / 84f
            val x = x(chest.lane)
            val y = y(chest.depth) - age * 12f
            pen.box(c, x - 13f, y - 9f, x + 13f, y + 9f, 4f, 0xff67462d.toInt(), treasureColor)
            pen.line(c, x - 12f, y - 2f, x + 12f, y - 2f, 2f, treasureColor)
            pen.box(c, x - 3f, y - 4f, x + 3f, y + 3f, 1f, treasureColor)
        }
        for (arc in run.arcs) {
            lightning(c, x(arc.fromLane), y(arc.fromDepth), x(arc.toLane), y(arc.toDepth),
                1f - (run.tick - arc.tick) / DEFENSE_EFFECT_TICKS.toFloat())
        }
        for (pulse in run.pulses) {
            val progress = (run.tick - pulse.tick) / DEFENSE_EFFECT_TICKS.toFloat()
            val radiusX = 6f + progress * .36f * DEFENSE_LANE_SCALE
            val radiusY = 6f + progress * abs(y(13f) - y(0f))
            val centerX = x(pulse.lane)
            val centerY = y(pulse.depth)
            pen.ring(c, centerX, centerY, radiusX, radiusY, 2.6f, faded(treasureColor, 1f - progress))
        }
        for (impact in run.impacts.asReversed().take(9).asReversed()) {
            val age = (run.tick - impact.tick) / 60f
            val x = x(impact.lane)
            val y = y(impact.depth) - age * 25f - 13f
            val color = if (impact.burn) ember else ink
            if (age < .2f) pen.circle(c, x, y(impact.depth), 3f, color)
            val damage = if (impact.damage % DEFENSE_POINT == 0) (impact.damage / DEFENSE_POINT).toString()
                else formatDefensePoints(impact.damage)
            pen.text(c, damage, x, y, 13f, faded(color, (1f - age) * .9f), true, true)
        }
        if (run.combo >= 3) {
            val elapsed = run.tick - run.lastKillAt
            val color = if (run.combo >= 10) treasureColor else lime
            val top = line - 61f
            pen.box(c, 282f, top, 376f, top + 30f, 6f, 0xe61b302b.toInt(), color)
            pen.text(c, "${run.combo} 连击", 329f, top + 14f, 16f, color, true, true)
            val remaining = 1f - elapsed.toFloat() / DEFENSE_COMBO_TICKS
            pen.line(c, 290f, top + 26f, 290f + 78f * remaining, top + 26f, 2f, color)
        }
        repeat(run.squad) { index ->
            drone(c, x(droneLane(run.lane, index, run.squad)), line + 13f, if (index == 0) lime else mint)
        }
        if (run.shieldReady) {
            pen.ring(c, x(run.lane), line + 13f, 13f, 13f, 1.8f, supplyColor)
        }
        if (run.hasPet) {
            val side = if (run.petLane > .62f) -.30f else .30f
            val x = x(run.petLane + side)
            val y = line + 20f
            pen.box(c, x - 8f, y - 3f, x + 6f, y + 4f, 3f, rescueColor)
            pen.poly(c, rescueColor, x + 2f, y - 3f, x + 4f, y - 9f, x + 7f, y - 5f,
                x + 11f, y - 3f, x + 10f, y + 1f, x + 4f, y + 2f)
            pen.line(c, x - 7f, y, x - 11f, y - 5f, 2f, rescueColor)
            pen.line(c, x - 5f, y + 3f, x - 6f, y + 7f, 2f, rescueColor)
            pen.line(c, x + 4f, y + 3f, x + 5f, y + 7f, 2f, rescueColor)
        }
        if (run.bolts.isNotEmpty() || run.targets.any { it.combat.hp > 0 && it.warning != null }) {
            val core = x(run.lane)
            pen.line(c, core - 6f, line + 26f, core + 6f, line + 26f, 2f, ink)
        }
        for (target in run.targets) {
            val warning = target.warning ?: continue
            if (target.combat.hp == 0) continue
            val progress = 1f - (warning.firesAt - run.tick) / DEFENSE_WARNING_TICKS.toFloat()
            warning(c, x(target.x), y(target.depth), x(warning.lane), line, progress)
        }
        for (bolt in run.bolts) {
            val x = x(bolt.lane)
            val y = y(bolt.depth)
            pen.circle(c, x, y, 6f, defenseThreatColor)
            pen.circle(c, x, y, 2.6f, ink)
            threatMarker(c, x(bolt.aimLane), line)
        }
    }

    private fun warning(c: Canvas, fromX: Float, fromY: Float, toX: Float, toY: Float, progress: Float) {
        val color = faded(defenseThreatColor, .42f + progress * .46f)
        for (index in 0 until 11) {
            val start = index / 11f
            val end = (index + .48f) / 11f
            pen.line(c, fromX + (toX - fromX) * start, fromY + (toY - fromY) * start,
                fromX + (toX - fromX) * end, fromY + (toY - fromY) * end, 2f, color)
        }
        pen.circle(c, fromX, fromY, 4f + progress * 3f, defenseThreatColor)
        threatMarker(c, toX, toY)
    }

    private fun threatMarker(c: Canvas, x: Float, y: Float) {
        val halfWidth = DEFENSE_REMOTE_HIT_RADIUS * DEFENSE_LANE_SCALE
        pen.box(c, x - halfWidth, y - 6f, x + halfWidth, y + 5f, 3f, 0x7aff655e, defenseThreatColor)
    }

    private fun lightning(c: Canvas, fromX: Float, fromY: Float, toX: Float, toY: Float, opacity: Float) {
        val dx = toX - fromX
        val dy = toY - fromY
        val length = hypot(dx, dy)
        val color = faded(lightningColor, opacity)
        if (length < 2f) {
            pen.circle(c, toX, toY, 7f, color)
            return
        }
        val bendX = -dy / length * 5f
        val bendY = dx / length * 5f
        val x1 = fromX + dx * .34f + bendX
        val y1 = fromY + dy * .34f + bendY
        val x2 = fromX + dx * .66f - bendX
        val y2 = fromY + dy * .66f - bendY
        pen.line(c, fromX, fromY, x1, y1, 2.6f, color)
        pen.line(c, x1, y1, x2, y2, 2.6f, color)
        pen.line(c, x2, y2, toX, toY, 2.6f, color)
        pen.circle(c, toX, toY, 3.5f, faded(ink, opacity))
    }

    private fun faded(color: Int, opacity: Float): Int =
        (color and 0xffffff) or ((opacity.coerceIn(0f, 1f) * 255).toInt() shl 24)

    private fun gate(c: Canvas, x: Float, y: Float, charge: DefenseGateCharge) {
        val halfWidth = DEFENSE_GATE_RADIUS * DEFENSE_LANE_SCALE
        pen.box(c, x - halfWidth, y - 19f, x + halfWidth, y + 19f, 5f, 0xff234a58.toInt(), supplyColor)
        pen.text(c, "${charge.kind.label} +${formatDefensePoints(charge.reward)}", x, y - 8f, 11f, supplyColor, true, true)
        pen.text(c, "血量 ${formatDefensePoints(charge.hp)}", x, y + 5f, 9f, ink, center = true)
        val width = halfWidth - 5f
        val progress = charge.progress
        pen.box(c, x - width, y + 12f, x + width, y + 15f, 1.5f, fieldEdge)
        if (progress > 0f) pen.box(c, x - width, y + 12f, x - width + 2f * width * progress, y + 15f, 1.5f, supplyColor)
    }

    private fun enemy(c: Canvas, x: Float, y: Float, target: DefenseTarget, tick: Int) {
        val kind = target.enemy ?: return
        val radius = kind.radius * 102f
        val color = if (target.frozen(tick)) supplyColor else enemyColor(kind)
        chassis(c, x, y, radius, color)
        if (kind == DefenseEnemy.SHOOTER) {
            pen.line(c, x, y + 2f, x, y + radius + 3f, 3f, color)
        }
        val fraction = target.combat.hp.toFloat() / target.maxHp
        pen.box(c, x - radius, y - radius - 6f, x + radius, y - radius - 2f, 2f, 0xff542e3c.toInt())
        pen.box(c, x - radius, y - radius - 6f, x - radius + radius * 2f * fraction, y - radius - 2f, 2f, color)
        val title = when (kind) {
            DefenseEnemy.ELITE -> "精英"
            DefenseEnemy.MINIBOSS -> "小首领"
            DefenseEnemy.BOSS -> "最终首领"
            else -> null
        }
        if (title != null) pen.text(c, title, x, y - radius - 16f, 12f, color, true, true)
        if (target.combat.burnLevel(tick) > 0) pen.circle(c, x - radius + 1f, y + radius * .53f, 3.4f, ember)
        if (target.combat.armorLevel(tick) > 0) pen.circle(c, x + radius - 1f, y + radius * .53f, 3.4f, GateStat.ARMOR.color)
    }

    private fun enemyColor(kind: DefenseEnemy): Int = when (kind) {
        DefenseEnemy.SCOUT -> ember
        DefenseEnemy.SWARM -> 0xffffcf89.toInt()
        DefenseEnemy.RUNNER -> runnerColor
        DefenseEnemy.ARMORED -> 0xffb7a5fb.toInt()
        DefenseEnemy.SHOOTER -> defenseThreatColor
        DefenseEnemy.ELITE -> eliteColor
        DefenseEnemy.MINIBOSS -> 0xffffaf95.toInt()
        DefenseEnemy.BOSS -> bossColor
    }

    private fun chassis(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        pen.poly(c, color, x - r, y - r * .26f, x - r * .49f, y - r * .76f,
            x + r * .49f, y - r * .76f, x + r, y - r * .26f, x + r * .61f, y + r * .62f,
            x - r * .61f, y + r * .62f)
        pen.box(c, x - r * .59f, y - r * .29f, x + r * .59f, y + r * .24f, 1.8f, 0xff342331.toInt())
        pen.circle(c, x, y, r * .16f, ink)
    }

    private fun drone(c: Canvas, x: Float, y: Float, color: Int) {
        pen.line(c, x, y + 3f, x, y + 12f, 2f, mint)
        pen.poly(c, color, x, y - 9f, x + 8f, y + 5f, x, y + 1f, x - 8f, y + 5f)
        pen.circle(c, x, y - 2f, 1.8f, 0xff24484b.toInt())
    }

    private fun x(lane: Float) = 200f + lane * DEFENSE_LANE_SCALE
}
