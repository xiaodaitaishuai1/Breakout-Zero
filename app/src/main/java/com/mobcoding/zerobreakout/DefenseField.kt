package com.mobcoding.zerobreakout

import android.graphics.Canvas
import kotlin.math.sin

internal val supplyColor = 0xff70ddff.toInt()
internal val treasureColor = 0xffffcf79.toInt()
private val floorColor = 0xff142730.toInt()
private val fieldEdge = 0xff34515c.toInt()
private val runnerColor = 0xffffb575.toInt()
private val eliteColor = 0xffff81a9.toInt()
private val bossColor = 0xffef7e8e.toInt()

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
            val x = x(bullet.lane)
            val color = when {
                bullet.burn > 0 -> GateStat.BURN.color
                bullet.armor > 0 -> GateStat.ARMOR.color
                bullet.hitsRemaining > 1 -> GateStat.PIERCE.color
                else -> lime
            }
            val head = y(bullet.position)
            val tail = y(maxOf(0f, bullet.position - 3.2f))
            pen.line(c, x, tail, x, head, 2.7f, color)
            pen.circle(c, x, head, 1.6f, ink)
        }
        for (target in run.targets.asReversed()) {
            if (target.combat.hp <= 0) continue
            val x = x(target.x)
            val y = y(target.depth)
            if (target.upgrade != null) card(c, x, y, target) else enemy(c, x, y, target, run.tick)
        }
        for (chest in run.chests) {
            val age = 1f - (chest.opensAt - run.tick) / 84f
            val x = x(chest.lane)
            val y = y(chest.depth) - age * 12f
            pen.box(c, x - 13f, y - 9f, x + 13f, y + 9f, 4f, 0xff67462d.toInt(), treasureColor)
            pen.line(c, x - 12f, y - 2f, x + 12f, y - 2f, 2f, treasureColor)
            pen.box(c, x - 3f, y - 4f, x + 3f, y + 3f, 1f, treasureColor)
        }
        for (impact in run.impacts.asReversed().take(18)) {
            val age = (run.tick - impact.tick) / 60f
            val x = x(impact.lane)
            val y = y(impact.depth) - age * 25f - 13f
            val color = if (impact.burn) ember else ink
            val alpha = ((1f - age) * 230).toInt().coerceIn(0, 255) shl 24
            if (age < .2f) pen.circle(c, x, y(impact.depth), 3f, color)
            pen.text(c, impact.damage.toString(), x, y, 13f, (color and 0xffffff) or alpha, true, true)
        }
        repeat(run.squad) { index ->
            drone(c, x(droneLane(run.lane, index, run.squad)), line + 13f, if (index == 0) lime else mint)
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
    }

    private fun card(c: Canvas, x: Float, y: Float, target: DefenseTarget) {
        val halfWidth = 48f
        pen.box(c, x - halfWidth, y - 15f, x + halfWidth, y + 15f, 5f, 0xff234a58.toInt(), supplyColor)
        pen.text(c, target.upgrade!!.title, x, y - 2f, 13f, supplyColor, true, true)
        val progress = 1f - target.combat.hp.toFloat() / target.hp
        pen.box(c, x - 40f, y + 7f, x + 40f, y + 10f, 1.5f, fieldEdge)
        if (progress > 0f) pen.box(c, x - 40f, y + 7f, x - 40f + 80f * progress, y + 10f, 1.5f, supplyColor)
    }

    private fun enemy(c: Canvas, x: Float, y: Float, target: DefenseTarget, tick: Int) {
        val kind = target.enemy ?: return
        val radius = kind.radius * 102f
        val color = when (kind) {
            DefenseEnemy.SCOUT -> ember
            DefenseEnemy.RUNNER -> runnerColor
            DefenseEnemy.ARMORED -> 0xffb7a5fb.toInt()
            DefenseEnemy.ELITE -> eliteColor
            DefenseEnemy.BOSS -> bossColor
        }
        chassis(c, x, y, radius, color)
        val fraction = target.combat.hp.toFloat() / target.hp
        pen.box(c, x - radius, y - radius - 6f, x + radius, y - radius - 2f, 2f, 0xff542e3c.toInt())
        pen.box(c, x - radius, y - radius - 6f, x - radius + radius * 2f * fraction, y - radius - 2f, 2f, color)
        if (kind == DefenseEnemy.ELITE || kind == DefenseEnemy.BOSS) {
            pen.text(c, if (kind == DefenseEnemy.BOSS) "首领" else "精英", x, y - radius - 16f, 12f, color, true, true)
        }
        if (target.combat.burnLevel(tick) > 0) pen.circle(c, x - radius + 1f, y + radius * .53f, 3.4f, ember)
        if (target.combat.armorLevel(tick) > 0) pen.circle(c, x + radius - 1f, y + radius * .53f, 3.4f, GateStat.ARMOR.color)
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

    private fun x(lane: Float) = 200f + lane * 164f
}
