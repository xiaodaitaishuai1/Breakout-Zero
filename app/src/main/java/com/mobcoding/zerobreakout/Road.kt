package com.mobcoding.zerobreakout

import android.graphics.Canvas
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal val GateStat.color: Int get() = when (this) {
    GateStat.SQUAD -> mint
    GateStat.DAMAGE -> 0xffffbd85.toInt()
    GateStat.FIRE_RATE -> 0xffffdf7c.toInt()
    GateStat.RANGE -> 0xffa6dcff.toInt()
    GateStat.SHIELD -> 0xffaebaff.toInt()
    GateStat.PROJECTILES -> 0xffe6b9ff.toInt()
}

internal class Road(private val pen: Drawing) {
    private data class Point(val y: Float, val scale: Float) {
        fun x(lane: Float) = 200f + lane * 173f * scale
    }

    private data class Palette(val sky: Int, val haze: Int, val ground: Int, val road: Int, val sun: Int)
    private val colors = listOf(
        Palette(0xff263b3d.toInt(), 0xff839087.toInt(), 0xff222f36.toInt(), 0xff34474c.toInt(), 0xffffbe91.toInt()),
        Palette(0xff342d36.toInt(), 0xff9a6b60.toInt(), 0xff322a31.toInt(), 0xff4d3c42.toInt(), 0xffffc490.toInt()),
        Palette(0xff222943.toInt(), 0xff687392.toInt(), 0xff212938.toInt(), 0xff363f56.toInt(), 0xffc9d9fa.toInt()),
        Palette(0xff16353c.toInt(), 0xff558880.toInt(), 0xff182f34.toInt(), 0xff325158.toInt(), 0xffa7efd1.toInt()),
        Palette(0xff272943.toInt(), 0xff726293.toInt(), 0xff241f36.toInt(), 0xff3d3555.toInt(), 0xffebc5fa.toInt()),
    )

    private fun point(height: Float, depth: Float): Point {
        val scale = 68f / (68f + depth.coerceAtLeast(-25f))
        return Point(height * (.19f + .595f * scale), scale)
    }

    fun draw(c: Canvas, height: Float, run: Run?, ambient: Float, stage: Int) {
        val palette = colors[stage]
        val distance = run?.distance ?: ambient * 3f
        val skyline = height * .328f
        pen.gradient(c, 0f, skyline + 56f, palette.sky, palette.haze)
        pen.box(c, 0f, skyline, 400f, height, 0f, palette.ground)
        pen.circle(c, 307f, skyline - 80f, 52f, 0x33e5c2a3)
        pen.circle(c, 307f, skyline - 80f, 33f, palette.sun)
        for (layer in 0..1) {
            for (index in 0..15) {
                val left = index * 28f - 25f + layer * 9f
                val tall = 19f + ((index * 71 + layer * 49) % 62)
                val y = skyline - tall * (if (layer == 0) 1f else .68f)
                val w = 20 + index * 13 % 9
                val color = if (layer == 0) 0xff455a5a.toInt() else palette.ground
                pen.box(c, left, y, left + w, skyline + 9, 0f, color)
                if (index % 4 == layer) {
                    pen.line(c, left + 5, y, left + 5, y - 12, 1f, color)
                }
                if (layer == 1 && index % 3 == 0) {
                    pen.box(c, left + 6, y + 11, left + 8, y + 13, 0f, 0xffb48d6c.toInt())
                }
            }
        }
        val far = point(height, 220f)
        val near = point(height, -25f)
        pen.poly(c, palette.road, far.x(-1.18f), far.y, far.x(1.18f), far.y,
            near.x(1.18f), near.y, near.x(-1.18f), near.y)
        pen.poly(c, 0x1812b5a0, far.x(0f), far.y, far.x(1.03f), far.y,
            near.x(1.03f), near.y, near.x(0f), near.y)
        for (side in intArrayOf(-1, 1)) {
            pen.line(c, far.x(side * 1.01f), far.y, near.x(side * 1.01f), near.y, 2.5f, 0xffa4aaa0.toInt())
            pen.line(c, far.x(side * 1.13f), far.y - 3f, near.x(side * 1.13f), near.y - 24f, 7f, palette.ground)
            pen.line(c, far.x(side * 1.13f), far.y - 3f, near.x(side * 1.13f), near.y - 24f, 1.8f, 0xff89a09a.toInt())
        }
        for (i in 14 downTo -1) {
            val depth = i * 16f - distance % 16f
            val a = point(height, depth)
            val b = point(height, depth + 5.6f)
            pen.poly(c, 0x99c4c4a9.toInt(), a.x(-.012f), a.y, a.x(.012f), a.y,
                b.x(.012f), b.y, b.x(-.012f), b.y)
            for (side in intArrayOf(-1, 1)) {
                val x = a.x(side * 1.12f)
                pen.line(c, x, a.y, x, a.y - 17 * a.scale, 2.8f * a.scale, 0xff78918d.toInt())
                if (i % 2 == 0) pen.circle(c, x, a.y - 17 * a.scale, 1.8f * a.scale, palette.sun)
            }
        }
        if (run == null) {
            val p = point(height, 28f)
            gate(c, p, -.54f, Gate(GateOp.ADD, 2))
            gate(c, p, .54f, Gate(GateOp.ADD, 1, GateStat.DAMAGE))
            squad(c, point(height, 8f), sin(ambient * .87f) * .21f, 1, ambient)
            return
        }

        val bossDepth = run.bossAt - run.distance
        if (run.distance >= run.bossApproachAt && bossDepth >= 0f && run.bossHp > 0) {
            aimGuide(c, height, bossDepth, run)
        }
        if (bossDepth in -5f..174f) boss(c, point(height, bossDepth), run)
        for (row in run.rows.asReversed()) {
            val depth = row.at - run.distance
            if (depth !in -5f..174f) continue
            val p = point(height, depth)
            for (target in row.targets) {
                if (target.cleared) continue
                val lane = target.data.lane
                when (val item = target.data.item) {
                    is Gate -> if (depth > 0f) gate(c, p, lane, item)
                    is Block -> block(c, p, lane, target.hp, item.reward)
                    is Hazard -> hazard(c, p, lane, item.loss)
                }
            }
        }
        squad(c, point(height, 0f), run.lane, run.squad, run.time)
        effects(c, height, run)
    }

    private fun aimGuide(c: Canvas, height: Float, bossDepth: Float, run: Run) {
        val front = point(height, min(34f + run.rangeBonus, bossDepth))
        val back = point(height, -4f)
        val radius = run.mode.bossHitRadius
        val color = if (run.bossAligned) lime else mint
        pen.poly(c, (color and 0x00ffffff) or 0x28000000,
            front.x(-radius), front.y, front.x(radius), front.y, back.x(radius), back.y, back.x(-radius), back.y)
        pen.line(c, front.x(-radius), front.y, back.x(-radius), back.y, 2f, color)
        pen.line(c, front.x(radius), front.y, back.x(radius), back.y, 2f, color)
    }

    private fun gate(c: Canvas, p: Point, lane: Float, item: Gate) {
        val s = p.scale
        val x = p.x(lane)
        val left = x - 78 * s
        val right = x + 78 * s
        val y = p.y
        val subtracts = item.operation == GateOp.SUBTRACT
        val color = if (subtracts) ember else item.stat.color
        val tint = if (subtracts) 0xeb602e29.toInt() else 0xee17343b.toInt()
        pen.poly(c, (color and 0x00ffffff) or 0x44000000,
            left, y - 4 * s, right, y - 4 * s, right + 7 * s, y + 13 * s, left - 7 * s, y + 13 * s)
        pen.box(c, left, y - 89 * s, right, y - 5 * s, 6 * s, tint, color)
        pen.line(c, left + 4 * s, y - 6 * s, right - 4 * s, y - 6 * s, 3.2f * s, color)
        pen.text(c, if (subtracts) "减员" else item.stat.label, x, y - 69 * s, 22 * s, color, true, true)
        pen.text(c, item.label, x, y - 32 * s, 39 * s, ink, true, true)
    }

    private fun block(c: Canvas, p: Point, lane: Float, hp: Int, reward: Int) {
        val s = p.scale
        val x = p.x(lane)
        val y = p.y
        pen.box(c, x - 48 * s, y - 58 * s, x + 48 * s, y - 3 * s, 5 * s, 0xff51443d.toInt(), 0xffd4a178.toInt())
        pen.poly(c, 0xff887061.toInt(), x - 48 * s, y - 58 * s, x - 37 * s, y - 70 * s,
            x + 37 * s, y - 70 * s, x + 48 * s, y - 58 * s)
        pen.text(c, hp.toString(), x, y - 35 * s, 27 * s, ink, true, true)
        pen.text(c, "+$reward", x, y - 13 * s, 14 * s, lime, true, true)
    }

    private fun hazard(c: Canvas, p: Point, lane: Float, loss: Int) {
        val s = p.scale
        val x = p.x(lane)
        val y = p.y
        pen.box(c, x - 57 * s, y - 20 * s, x + 57 * s, y + 2 * s, 4 * s, 0xffa04e43.toInt())
        for (i in -2..2) {
            val tip = x + i * 20 * s
            pen.poly(c, ember, tip - 8 * s, y - 9 * s, tip, y - 35 * s, tip + 8 * s, y - 9 * s)
        }
        pen.text(c, "−$loss", x, y - 49 * s, 23 * s, ember, true, true)
    }

    private fun boss(c: Canvas, p: Point, run: Run) {
        val x = p.x(0f)
        val s = p.scale
        val y = p.y - 47 * s
        pen.poly(c, 0xff7e4f5b.toInt(), x - 96 * s, y + 40 * s, x - 93 * s, y - 9 * s,
            x - 70 * s, y - 29 * s, x + 70 * s, y - 29 * s, x + 93 * s, y - 9 * s, x + 96 * s, y + 40 * s)
        pen.poly(c, 0xffc47a72.toInt(), x - 63 * s, y - 5 * s, x - 43 * s, y - 47 * s,
            x + 43 * s, y - 47 * s, x + 63 * s, y - 5 * s, x + 47 * s, y + 31 * s, x - 47 * s, y + 31 * s)
        pen.circle(c, x, y - 4 * s, 24 * s, 0xff50343e.toInt())
        pen.circle(c, x, y - 4 * s, 14 * s, if (run.bossHp > 0) ember else lime)
        pen.box(c, x - 73 * s, y - 71 * s, x + 73 * s, y - 62 * s, 4 * s, 0xff402f35.toInt())
        pen.box(c, x - 73 * s, y - 71 * s, x + (146f * run.bossHp / run.bossMaxHp - 73) * s,
            y - 62 * s, 4 * s, ember)
        pen.text(c, "机械守卫", x, y - 90 * s, 20 * s, ink, true, true)
    }

    private fun squad(c: Canvas, p: Point, lane: Float, size: Int, time: Float) {
        if (size == 0) return
        val displayed = min(44, size)
        val columns = min(8, ceil(sqrt(displayed * 1.6f)).toInt())
        val center = p.x(lane)
        for (index in displayed - 1 downTo 0) {
            val row = index / columns
            val rowCount = min(columns, displayed - row * columns)
            val x = (center + (index % columns - (rowCount - 1) * .5f) * 17f).coerceIn(13f, 387f)
            val y = p.y - row * 16 - 11 + sin(time * 5 + index) * 2f
            pen.line(c, x, y + 4, x, y + 13 + sin(time * 13 + index) * 2f, 2f, mint)
            pen.poly(c, if (index == 0) lime else 0xffbbe9c8.toInt(), x, y - 11,
                x + 9, y + 6, x + 3, y + 3, x, y + 7, x - 3, y + 3, x - 9, y + 6)
            pen.poly(c, 0xff37655d.toInt(), x, y - 5, x + 2.8f, y + 1, x - 2.8f, y + 1)
        }
        val chip = center.coerceIn(35f, 365f)
        pen.box(c, chip - 29, p.y + 11, chip + 29, p.y + 36, 8f, 0xff162a2a.toInt(), lime)
        pen.text(c, size.toString(), chip, p.y + 23, 17f, lime, true, true)
    }

    private fun effects(c: Canvas, height: Float, run: Run) {
        val here = point(height, 0f)
        for (effect in run.effects) {
            val age = run.time - effect.birth
            val destination = point(height, effect.at - run.distance)
            val x = destination.x(effect.lane)
            val y = destination.y - 38 * destination.scale
            if (effect.kind == EffectKind.SHOT) {
                if (age > .14f) continue
                val start = (age / .14f).coerceIn(0f, 1f)
                val end = min(1f, start + .32f)
                val sx = here.x(effect.shotFrom)
                pen.line(c, sx + (x - sx) * start, here.y + (y - here.y) * start,
                    sx + (x - sx) * end, here.y + (y - here.y) * end, 3f, lime)
            } else if (effect.amount != 0) {
                val opacity = ((1f - age / .9f).coerceIn(0f, 1f) * 255).toInt() shl 24
                val color = if (effect.kind == EffectKind.DAMAGE) ember else effect.stat?.color ?: lime
                val amount = if (effect.amount >= 0) "+" + effect.amount else effect.amount.toString()
                val label = effect.stat?.let { "${it.label} $amount" } ?: amount
                pen.text(c, label, x.coerceIn(54f, 346f), y - 18f - age * 59f,
                    24f, (color and 0x00ffffff) or opacity, true, true)
            }
        }
    }
}
