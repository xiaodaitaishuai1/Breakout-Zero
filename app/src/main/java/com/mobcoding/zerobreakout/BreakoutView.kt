package com.mobcoding.zerobreakout

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

private const val WIDTH = 400f
internal val ink = 0xffeef9ee.toInt()
internal val muted = 0xffafc5c2.toInt()
internal val lime = 0xffdcff94.toInt()
internal val mint = 0xff72ead3.toInt()
internal val ember = 0xffff9b74.toInt()
private val dark = 0xff121f23.toInt()
private val panel = 0xff192d30.toInt()
private val border = 0xff3d5b5d.toInt()
private enum class Screen { HOME, LEVELS, RUN }

class BreakoutView(context: Context) : View(context) {
    private val prefs = context.getSharedPreferences("breakout", Context.MODE_PRIVATE)
    private val pen = Drawing()
    private val road = Road(pen)
    private val hits = mutableListOf<Hit>()
    private var screen = Screen.HOME
    private var mode = PlayMode.entries.firstOrNull { it.storageId == prefs.getString("mode", null) }
        ?: PlayMode.NORMAL
    private var stage = unlocked(mode)
    private var run = Run(stages[stage], mode)
    private var haptics = prefs.getBoolean("haptics", true)
    private var resultSaved = false
    private var lastFrame = 0L
    private var ambient = 0f
    private var scale = 1f
    private var h = 800f
    private var safeTop = 0f
    private var safeBottom = 0f
    private var downX = 0f
    private var draggedFrom = 0f
    private var aim = 0f
    private var pointer = MotionEvent.INVALID_POINTER_ID
    private var tapped: Hit? = null
    private var lastEffect = -1f
    private data class Hit(val bounds: RectF, val action: () -> Unit)

    init {
        isFocusableInTouchMode = true
        contentDescription = "零号突围。左右拖动无人机编队，穿过数字门强化，自动射击。"
        setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 28) {
                safeTop = insets.displayCutout?.safeInsetTop?.toFloat() ?: 0f
                safeBottom = insets.displayCutout?.safeInsetBottom?.toFloat() ?: 0f
            }
            insets
        }
    }

    override fun onSizeChanged(w: Int, height: Int, oldw: Int, oldh: Int) {
        scale = w / WIDTH
        h = height / scale
    }

    fun suspendRun() {
        run.pause()
        pointer = MotionEvent.INVALID_POINTER_ID
        tapped = null
        lastFrame = 0L
        invalidate()
    }

    // Normal reads and writes the original save keys.
    private fun PlayMode.progressKey(key: String) = if (this == PlayMode.NORMAL) key else "${storageId}_$key"

    private fun unlocked(mode: PlayMode) = prefs.getInt(mode.progressKey("unlocked"), 0).coerceIn(stages.indices)

    private fun selectMode(selected: PlayMode) {
        mode = selected
        stage = unlocked(selected)
        prefs.edit().putString("mode", selected.storageId).apply()
    }

    private fun launch(index: Int, playMode: PlayMode = mode) {
        stage = index
        run = Run(stages[index], playMode)
        aim = 0f
        lastEffect = -1f
        resultSaved = false
        lastFrame = 0L
        screen = Screen.RUN
        requestFocus()
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, .05f)
        lastFrame = now
        ambient += dt
        if (screen == Screen.RUN) {
            run.step(dt)
            val effect = run.effects.lastOrNull { it.kind != EffectKind.SHOT }
            if (effect != null && effect.birth > lastEffect) {
                lastEffect = effect.birth
                if (haptics) performHapticFeedback(if (effect.kind == EffectKind.DAMAGE)
                    HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP)
            }
            if (run.phase == Phase.WON && !resultSaved) {
                resultSaved = true
                val next = maxOf(unlocked(run.mode), min(stage + 1, stages.lastIndex))
                val bestKey = run.mode.progressKey("best_$stage")
                val best = maxOf(run.squad, prefs.getInt(bestKey, 0))
                prefs.edit().putInt(run.mode.progressKey("unlocked"), next).putInt(bestKey, best).apply()
            }
        }
        c.save()
        c.scale(scale, scale)
        hits.clear()
        road.draw(c, h, if (screen == Screen.RUN) run else null, ambient, stage)
        when (screen) {
            Screen.HOME -> home(c)
            Screen.LEVELS -> levels(c)
            Screen.RUN -> {
                hud(c)
                if (run.phase != Phase.RUNNING) result(c)
            }
        }
        c.restore()
        postInvalidateOnAnimation()
    }

    private fun steer(x: Float) {
        aim = x.coerceIn(-.9f, .9f)
        run.steer(aim)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val index = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x / scale
                tapped = hits.lastOrNull { it.bounds.contains(downX, event.y / scale) }
                if (tapped == null && screen == Screen.RUN && run.phase == Phase.RUNNING) {
                    pointer = event.getPointerId(index)
                    draggedFrom = aim
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val move = event.findPointerIndex(pointer)
                if (move >= 0) steer(draggedFrom + (event.getX(move) / scale - downX) / 150f)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(index) == pointer) pointer = MotionEvent.INVALID_POINTER_ID
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    val action = tapped
                    tapped = null
                    if (action?.bounds?.contains(event.x / scale, event.y / scale) == true) {
                        performClick()
                        action.action()
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                pointer = MotionEvent.INVALID_POINTER_ID
                tapped = null
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onKeyDown(code: Int, event: KeyEvent?): Boolean {
        if (screen == Screen.HOME && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            val offset = if (code == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
            val selection = (mode.ordinal + offset).coerceIn(PlayMode.entries.indices)
            selectMode(PlayMode.entries[selection])
            return true
        }
        if (screen == Screen.RUN && run.phase == Phase.RUNNING) {
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                steer(aim + if (code == KeyEvent.KEYCODE_DPAD_LEFT) -.54f else .54f)
                return true
            }
        }
        if (code == KeyEvent.KEYCODE_ENTER) {
            if (screen == Screen.HOME) {
                launch(unlocked(mode))
                return true
            }
            if (screen == Screen.RUN && run.phase != Phase.RUNNING) {
                continueAction()
                return true
            }
        }
        return super.onKeyDown(code, event)
    }

    private fun home(c: Canvas) {
        pen.gradient(c, 0f, h * .46f, 0xff102025.toInt(), 0x00102025)
        val top = maxOf(safeTop / scale + 30, h * .095f)
        pen.text(c, "ZERO BREAKOUT", 27f, top, 14f, lime, true)
        pen.text(c, "零号突围", 23f, top + 55, 58f, ink, true)
        pen.text(c, "左右拖动 · 自动射击", 27f, top + 106, 17f, muted)
        pen.box(c, 27f, top + 133, 78f, top + 136, 0f, lime)
        val end = h - maxOf(safeBottom / scale + 10f, 27f)
        pen.gradient(c, end - 206, end + 27, 0x00122025, 0xff122025.toInt())
        PlayMode.entries.forEachIndexed { index, option ->
            val left = 24f + 120f * index
            val right = left + 112f
            val selected = option == mode
            pen.box(c, left, end - 166, right, end - 120, 9f, if (selected) 0xff34463a.toInt() else panel,
                if (selected) lime else border)
            pen.text(c, option.label, (left + right) / 2, end - 143, 16f, if (selected) lime else ink, true, true)
            hits.add(Hit(RectF(left, end - 166, right, end - 120)) { selectMode(option) })
        }
        button(c, 24f, end - 109, 376f, end - 55, "开始突围", true) { launch(unlocked(mode)) }
        button(c, 24f, end - 44, 260f, end, "选择关卡") { screen = Screen.LEVELS }
        button(c, 270f, end - 44, 376f, end, if (haptics) "震动开" else "震动关") {
            haptics = !haptics
            prefs.edit().putBoolean("haptics", haptics).apply()
        }
    }

    private fun levels(c: Canvas) {
        pen.box(c, 0f, 0f, WIDTH, h, 0f, 0xe9112023.toInt())
        val top = maxOf(safeTop / scale + 12, 32f)
        button(c, 24f, top, 115f, top + 46, "返回") { screen = Screen.HOME }
        pen.text(c, "选择关卡", 24f, top + 91, 34f, ink, true)
        pen.text(c, mode.label, 348f, top + 91, 16f, lime, true, true)
        val height = min(76f, (h - top - 157) / 6)
        val unlocked = unlocked(mode)
        stages.forEachIndexed { index, item ->
            val y = top + 128 + index * (height + 9f)
            val ready = index <= unlocked
            pen.box(c, 24f, y, 376f, y + height, 11f, panel, border)
            pen.text(c, (index + 1).toString().padStart(2, '0'), 44f, y + height / 2, 21f,
                if (ready) lime else muted, true)
            pen.text(c, item.name, 89f, y + height / 2 - 11, 20f, ink, true)
            val best = prefs.getInt(mode.progressKey("best_$index"), 0)
            val sub = if (best > 0) "最高保留 $best 台" else if (ready) "可出击" else "完成上一关解锁"
            pen.text(c, sub, 89f, y + height / 2 + 14, 13f, muted)
            if (ready) {
                pen.text(c, "→", 344f, y + height / 2, 24f, lime, true, true)
                hits.add(Hit(RectF(24f, y, 376f, y + height)) { launch(index) })
            }
        }
    }

    private fun hud(c: Canvas) {
        val top = maxOf(safeTop / scale + 12, 29f)
        pen.gradient(c, 0f, top + 158, 0xff14232a.toInt(), 0x0014232a)
        pen.text(c, "${run.mode.label} · 关卡 ${stage + 1} / ${stages.size}", 21f, top + 9, 12f, lime, true)
        pen.text(c, run.stage.name, 20f, top + 35, 25f, ink, true)
        if (run.phase == Phase.RUNNING) button(c, 331f, top, 377f, top + 44, "Ⅱ") { suspendRun() }
        pen.box(c, 21f, top + 63, 377f, top + 69, 3f, border)
        val progress = if (run.phase == Phase.WON) 1f else (run.distance / run.bossAt).coerceIn(0f, 1f)
        pen.box(c, 21f, top + 63, 21 + 356 * progress, top + 69, 3f, lime)
        statChip(c, GateStat.SQUAD, run.squad.toString(), 21f, top + 79)
        statChip(c, GateStat.DAMAGE, run.damage.toString(), 142f, top + 79)
        statChip(c, GateStat.FIRE_RATE, "${run.fireRate}/秒", 263f, top + 79)
        statChip(c, GateStat.RANGE, "+${run.rangeBonus}", 21f, top + 109)
        statChip(c, GateStat.SHIELD, run.shields.toString(), 142f, top + 109)
        statChip(c, GateStat.PROJECTILES, run.projectiles.toString(), 263f, top + 109)
        val hint = when {
            run.distance >= run.bossApproachAt && run.bossHp > 0 -> "对准高亮中线，击破机械守卫"
            run.distance < run.rows.first().at && run.mode == PlayMode.PURE -> "穿过人数 +2 的门，再回到路中央"
            run.distance < run.rows.first().at -> run.stage.description
            else -> null
        }
        if (hint != null) {
            val y = h - maxOf(safeBottom / scale + 28, 43f)
            pen.box(c, 24f, y - 19, 376f, y + 19, 8f, 0xe1192c30.toInt())
            pen.text(c, hint, 200f, y, 14f, ink, true, true)
        }
    }

    private fun statChip(c: Canvas, stat: GateStat, value: String, x: Float, y: Float) {
        pen.box(c, x, y, x + 114f, y + 25f, 5f, 0xe6192d35.toInt())
        pen.text(c, stat.label, x + 8f, y + 12.5f, 13f, stat.color, true)
        pen.text(c, value, x + 78f, y + 12.5f, 15f, ink, true, true)
    }

    private fun continueAction() = when (run.phase) {
        Phase.PAUSED -> { run.resume(); lastFrame = 0L }
        Phase.WON -> if (stage == stages.lastIndex) { screen = Screen.LEVELS } else launch(stage + 1, run.mode)
        Phase.LOST -> launch(stage, run.mode)
        Phase.RUNNING -> Unit
    }

    private fun result(c: Canvas) {
        pen.box(c, 0f, 0f, WIDTH, h, 0f, 0xaa0a1114.toInt())
        val y = h * .5f
        pen.box(c, 24f, y - 129, 376f, y + 139, 16f, panel, border)
        val (title, sub, next) = when (run.phase) {
            Phase.WON -> Triple(if (stage == stages.lastIndex) "突围完成" else "成功突围",
                "保留 " + run.squad + " 台无人机 · 击破 " + run.destroyed + " 个路障",
                if (stage == stages.lastIndex) "返回关卡" else "下一关")
            Phase.LOST -> if (run.distance >= run.bossAt) {
                Triple("守卫未击破", "沿路扩编、强化火力，关底对准中线", "再试一次")
            } else {
                Triple("编队失联", "穿过增益门扩编，避开减员门和尖刺", "再试一次")
            }
            else -> Triple("已暂停", run.stage.name, "继续游戏")
        }
        pen.text(c, run.mode.label, 200f, y - 108, 13f, lime, true, true)
        pen.text(c, title, 200f, y - 72, 36f, ink, true, true)
        pen.text(c, sub, 200f, y - 27, 15f, muted, false, true)
        button(c, 48f, y + 12, 352f, y + 63, next, true, ::continueAction)
        button(c, 48f, y + 76, 352f, y + 119, "回到首页") { screen = Screen.HOME }
    }

    private fun button(c: Canvas, left: Float, top: Float, right: Float, bottom: Float,
                       text: String, primary: Boolean = false, action: () -> Unit) {
        pen.box(c, left, top, right, bottom, 9f, if (primary) lime else panel, if (primary) null else border)
        pen.text(c, text, (left + right) / 2, (top + bottom) / 2,
            if (primary) 20f else 15f, if (primary) dark else ink, true, true)
        hits.add(Hit(RectF(left, top, right, bottom), action))
    }
}

internal class Drawing {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val bold = Typeface.create("sans-serif", Typeface.BOLD)
    private val regular = Typeface.create("sans-serif", Typeface.NORMAL)

    fun box(c: Canvas, x: Float, y: Float, right: Float, bottom: Float, radius: Float, color: Int, border: Int? = null) {
        paint.color = color
        c.drawRoundRect(x, y, right, bottom, radius, radius, paint)
        if (border != null) {
            paint.color = border
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            c.drawRoundRect(x, y, right, bottom, radius, radius, paint)
            paint.style = Paint.Style.FILL
        }
    }

    fun gradient(c: Canvas, top: Float, end: Float, first: Int, last: Int) {
        paint.color = -1
        paint.shader = LinearGradient(0f, top, 0f, end, first, last, Shader.TileMode.CLAMP)
        c.drawRect(0f, top, WIDTH, end, paint)
        paint.shader = null
    }

    fun text(c: Canvas, text: String, x: Float, y: Float, size: Float, color: Int,
             strong: Boolean = false, center: Boolean = false) {
        paint.color = color
        paint.textSize = size
        paint.typeface = if (strong) bold else regular
        paint.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        c.drawText(text, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    fun poly(c: Canvas, color: Int, vararg xy: Float) {
        path.rewind()
        path.moveTo(xy[0], xy[1])
        for (i in 2 until xy.size step 2) path.lineTo(xy[i], xy[i + 1])
        path.close()
        paint.color = color
        c.drawPath(path, paint)
    }

    fun line(c: Canvas, x: Float, y: Float, endX: Float, endY: Float, weight: Float, color: Int) {
        paint.color = color
        paint.strokeWidth = weight
        c.drawLine(x, y, endX, endY, paint)
    }

    fun circle(c: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        paint.color = color
        c.drawCircle(x, y, radius, paint)
    }
}
