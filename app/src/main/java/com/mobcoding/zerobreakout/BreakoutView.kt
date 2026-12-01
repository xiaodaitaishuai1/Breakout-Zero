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
import kotlin.math.min
import kotlin.random.Random

private const val WIDTH = 400f
internal val ink = 0xffeef9ee.toInt()
internal val muted = 0xffafc5c2.toInt()
internal val lime = 0xffdcff94.toInt()
internal val mint = 0xff72ead3.toInt()
internal val ember = 0xffff9b74.toInt()
private val dark = 0xff121f23.toInt()
private val panel = 0xff192d30.toInt()
private val border = 0xff3d5b5d.toInt()
private enum class Screen { HOME, DEFENSE_LEVELS, DEFENSE, LEVELS, RUN }

class BreakoutView(context: Context) : View(context) {
    private val prefs = context.getSharedPreferences("breakout", Context.MODE_PRIVATE)
    private val pen = Drawing()
    private val road = Road(pen)
    private val defenseField = DefenseField(pen)
    private val hits = mutableListOf<Hit>()
    private var screen = Screen.HOME
    private var mode = PlayMode.entries.firstOrNull { it.storageId == prefs.getString("mode", null) }
        ?: PlayMode.NORMAL
    private var stage = unlocked(mode)
    private var run = Run(stages[stage], mode)
    private var defense = DefenseRun(Random.nextInt())
    private var defenseBest = prefs.getInt("defense_best_waves", 0)
    private var defenseKills = prefs.getInt("defense_best_kills", 0)
    private var defenseUnlocked = prefs.getInt("defense_unlocked_stage", 0).coerceIn(DefenseStage.entries.indices)
    private var defenseStage = DefenseStage.OUTPOST
    private var monsterDensity = defenseDensity(prefs.getInt("defense_monster_density", DEFENSE_DEFAULT_DENSITY))
    private val densityBounds = RectF()
    private var densityPointer = MotionEvent.INVALID_POINTER_ID
    private var selectedUpgrade = 0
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
        contentDescription = "零号突围。左右拖动无人机，自动射击，守住防线。"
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
        if (screen == Screen.DEFENSE) defense.pause()
        if (screen == Screen.RUN) run.pause()
        pointer = MotionEvent.INVALID_POINTER_ID
        densityPointer = MotionEvent.INVALID_POINTER_ID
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

    private fun launchDefense() {
        defense = DefenseRun(Random.nextInt(), defenseStage, monsterDensity)
        pointer = MotionEvent.INVALID_POINTER_ID
        aim = 0f
        lastFrame = 0L
        selectedUpgrade = 0
        screen = Screen.DEFENSE
        requestFocus()
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, .05f)
        lastFrame = now
        ambient += dt
        if (screen == Screen.RUN) {
            run.step(dt)
            val effect = run.effects.lastOrNull {
                it.kind != EffectKind.HIT && it.kind != EffectKind.BURN && it.kind != EffectKind.PET_MARK
            }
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
        if (screen == Screen.DEFENSE) advanceDefense(dt)
        c.save()
        c.scale(scale, scale)
        hits.clear()
        if (screen == Screen.HOME || screen == Screen.DEFENSE_LEVELS || screen == Screen.DEFENSE) {
            val active = if (screen == Screen.DEFENSE) defense else null
            val fieldTop = if (active == null) h * .38f else defenseTop() + 122f
            val fieldBottom = if (active == null) 153f else safeBottom / scale
            defenseField.draw(c, h, fieldTop, fieldBottom, active, ambient)
        } else {
            road.draw(c, h, if (screen == Screen.RUN) run else null, ambient, stage)
        }
        when (screen) {
            Screen.HOME -> home(c)
            Screen.DEFENSE_LEVELS -> defenseLevels(c)
            Screen.DEFENSE -> {
                defenseHud(c)
                if (defense.phase != DefensePhase.RUNNING) defenseOverlay(c)
            }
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
        if (screen == Screen.DEFENSE) defense.steer(aim) else run.steer(aim)
    }

    private fun canSteer() =
        screen == Screen.DEFENSE && defense.phase == DefensePhase.RUNNING ||
            screen == Screen.RUN && run.phase == Phase.RUNNING

    private fun advanceDefense(dt: Float) {
        val previousPhase = defense.phase
        val hearts = defense.hearts
        val lastUpgradeAt = defense.lastUpgradeAt
        val previousCombo = defense.combo
        defense.step(dt)
        if (defense.phase == DefensePhase.CHOOSING && previousPhase != defense.phase) {
            selectedUpgrade = 0
            pointer = MotionEvent.INVALID_POINTER_ID
        }
        if (haptics && (hearts > defense.hearts || lastUpgradeAt != defense.lastUpgradeAt ||
                defense.phase == DefensePhase.CHOOSING && previousPhase != defense.phase)) {
            performHapticFeedback(if (hearts > defense.hearts) HapticFeedbackConstants.LONG_PRESS
                else HapticFeedbackConstants.KEYBOARD_TAP)
        } else if (haptics && (previousCombo < 5 && defense.combo >= 5 || previousCombo < 15 && defense.combo >= 15)) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        val ended = defense.phase == DefensePhase.WON || defense.phase == DefensePhase.LOST ||
            defense.phase == DefensePhase.TIMED_OUT
        if (defense.phase == DefensePhase.WON) {
            val unlocked = defense.stage.unlockAfterWin(defenseUnlocked)
            if (unlocked > defenseUnlocked) {
                defenseUnlocked = unlocked
                prefs.edit().putInt("defense_unlocked_stage", unlocked).apply()
            }
        }
        if (defense.wavesCleared > defenseBest || ended && defense.kills > defenseKills) {
            defenseBest = maxOf(defenseBest, defense.wavesCleared)
            defenseKills = maxOf(defenseKills, defense.kills)
            prefs.edit().putInt("defense_best_waves", defenseBest).putInt("defense_best_kills", defenseKills).apply()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val index = event.actionIndex
        if (screen == Screen.DEFENSE_LEVELS && handleDensityTouch(event)) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x / scale
                tapped = hits.lastOrNull { it.bounds.contains(downX, event.y / scale) }
                if (tapped == null && canSteer()) {
                    pointer = event.getPointerId(index)
                    draggedFrom = aim
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val move = event.findPointerIndex(pointer)
                if (move >= 0 && canSteer()) {
                    val laneScale = if (screen == Screen.DEFENSE) DEFENSE_LANE_SCALE else 150f
                    steer(draggedFrom + (event.getX(move) / scale - downX) / laneScale)
                }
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

    private fun handleDensityTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val x = event.x / scale
                if (!densityBounds.contains(x, event.y / scale)) return false
                tapped = null
                densityPointer = event.getPointerId(event.actionIndex)
                updateDensityAt(x)
            }
            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(densityPointer)
                if (index < 0) return false
                updateDensityAt(event.getX(index) / scale)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                if (densityPointer == MotionEvent.INVALID_POINTER_ID) return false
                val index = event.actionIndex
                if (event.actionMasked == MotionEvent.ACTION_CANCEL || event.getPointerId(index) == densityPointer) {
                    if (event.actionMasked != MotionEvent.ACTION_CANCEL) updateDensityAt(event.getX(index) / scale)
                    densityPointer = MotionEvent.INVALID_POINTER_ID
                }
            }
            else -> return densityPointer != MotionEvent.INVALID_POINTER_ID
        }
        return true
    }

    private fun updateDensityAt(x: Float) {
        val fraction = ((x - densityBounds.left - 12f) / (densityBounds.width() - 24f)).coerceIn(0f, 1f)
        setMonsterDensity(DEFENSE_MIN_DENSITY +
            (fraction * (DEFENSE_MAX_DENSITY - DEFENSE_MIN_DENSITY)).toInt())
    }

    private fun setMonsterDensity(value: Int) {
        val snapped = defenseDensity(value)
        if (monsterDensity == snapped) return
        monsterDensity = snapped
        prefs.edit().putInt("defense_monster_density", monsterDensity).apply()
        invalidate()
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onKeyDown(code: Int, event: KeyEvent?): Boolean {
        if (screen == Screen.DEFENSE_LEVELS) {
            when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    val direction = if (code == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                    setMonsterDensity(monsterDensity + direction * DEFENSE_DENSITY_STEP)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    val direction = if (code == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
                    defenseStage = DefenseStage.entries[(defenseStage.ordinal + direction).coerceIn(0, defenseUnlocked)]
                    invalidate()
                    return true
                }
            }
        }
        if (screen == Screen.LEVELS && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            val offset = if (code == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
            val selection = (mode.ordinal + offset).coerceIn(PlayMode.entries.indices)
            selectMode(PlayMode.entries[selection])
            return true
        }
        if (canSteer()) {
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                steer(aim + if (code == KeyEvent.KEYCODE_DPAD_LEFT) -.54f else .54f)
                return true
            }
        }
        if (screen == Screen.DEFENSE && defense.phase == DefensePhase.CHOOSING &&
            (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)) {
            val offset = if (code == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
            selectedUpgrade = (selectedUpgrade + offset).coerceIn(defense.choices.indices)
            return true
        }
        if (code == KeyEvent.KEYCODE_ENTER) {
            if (screen == Screen.HOME) {
                openDefenseLevels()
                return true
            }
            if (screen == Screen.DEFENSE_LEVELS) {
                launchDefense()
                return true
            }
            if (screen == Screen.DEFENSE && defense.phase != DefensePhase.RUNNING) {
                when (defense.phase) {
                    DefensePhase.CHOOSING -> chooseDefenseUpgrade(defense.choices[selectedUpgrade])
                    DefensePhase.PAUSED -> resumeDefense()
                    else -> launchDefense()
                }
                return true
            }
            if (screen == Screen.RUN && run.phase != Phase.RUNNING) {
                continueAction()
                return true
            }
        }
        return super.onKeyDown(code, event)
    }

    private fun defenseTop() = maxOf(safeTop / scale + 10f, 23f)

    private fun defenseHud(c: Canvas) {
        val top = defenseTop()
        val timeLeft = defense.secondsLeft
        val time = "${timeLeft / 60}:${(timeLeft % 60).toString().padStart(2, '0')}"
        val wave = if (defense.wave == defense.waveCount) "首领波" else "敌袭"
        pen.text(c, "$wave  ${defense.wave} / ${defense.waveCount}", 22f, top + 14f, 24f, ink, true)
        pen.text(c, time, 276f, top + 14f, 20f, if (timeLeft <= 20) defenseThreatColor else ink, true, true)
        button(c, 332f, top - 3f, 377f, top + 31f, "Ⅱ", action = ::suspendRun)
        pen.box(c, 22f, top + 35f, 377f, top + 40f, 2.5f, border)
        if (defense.waveProgress > 0f) {
            pen.box(c, 22f, top + 35f, 22f + 355f * defense.waveProgress, top + 40f, 2.5f, lime)
        }
        statChip(c, GateStat.SQUAD, defense.squad.toString(), 21f, top + 49f)
        statChip(c, GateStat.DAMAGE, defense.damage.toString(), 142f, top + 49f)
        statChip(c, GateStat.FIRE_RATE, "${defense.rate}/秒", 263f, top + 49f)
        val upgrades = buildList {
            if (defense.lightning > 0) add("闪电 ${defense.lightning}")
            if (defense.pierce > 0) add("穿透 ${defense.pierce}")
            if (defense.ice > 0) add("冰冻 ${defense.ice}")
            if (defense.shockwave > 0) add("震荡 ${defense.shockwave}")
            if (defense.intercept > 0) add("护盾 ${defense.intercept}")
            if (defense.burn > 0) add("灼伤 ${defense.burn}")
            if (defense.armor > 0) add("破甲 ${defense.armor}")
            if (defense.hasPet) add("侦察犬")
        }
        if (upgrades.isNotEmpty()) {
            upgrades.chunked(5).forEachIndexed { index, row ->
                pen.text(c, row.joinToString("  ·  "), 23f, top + 91f + index * 17f, 12f, muted, true)
            }
        }
        val bottom = h - maxOf(26f, safeBottom / scale + 12f)
        pen.text(c, "防线", 23f, bottom, 15f, ink, true)
        for (index in 0 until DEFENSE_MAX_HEARTS) {
            pen.heart(c, 84f + index * 22f, bottom,
                if (index < defense.hearts) 0xffff8f9d.toInt() else 0xff4c5860.toInt())
        }
        pen.text(c, "击破 ${defense.kills}", 308f, bottom, 14f, muted, true)
        val upgrade = defense.lastUpgrade
        val hint = when {
            upgrade != null && defense.tick - defense.lastUpgradeAt < 2 * TICKS_PER_SECOND -> "已获得 $upgrade"
            defense.seconds < 4 -> "左右拖动 · 自动射击"
            defense.seconds < 10 -> "蓝门打满立即领取，未满到防线结算"
            else -> null
        }
        if (hint != null) pen.text(c, hint, 200f, bottom - 31f, 14f, supplyColor, true, true)
    }

    private fun resumeDefense() {
        defense.resume()
        lastFrame = 0L
    }

    private fun chooseDefenseUpgrade(upgrade: DefenseReward) {
        if (defense.choose(upgrade)) {
            lastFrame = 0L
            if (haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    private fun defenseOverlay(c: Canvas) {
        hits.clear()
        pen.box(c, 0f, 0f, WIDTH, h, 0f, 0xb909141c.toInt())
        val y = h * .5f
        if (defense.phase == DefensePhase.CHOOSING) {
            pen.box(c, 22f, y - 159f, 378f, y + 161f, 16f, panel, treasureColor)
            val title = if (defense.choosingWaveReward) "第 ${defense.wave} 波完成" else "战利品宝箱"
            pen.text(c, title, 200f, y - 124f, 28f, treasureColor, true, true)
            pen.text(c, "选一项强化，继续守线", 200f, y - 90f, 15f, muted, center = true)
            defense.choices.forEachIndexed { index, upgrade ->
                val top = y - 67f + index * 70f
                val selected = selectedUpgrade == index
                pen.box(c, 39f, top, 361f, top + 61f, 8f, if (selected) 0xff35463c.toInt() else dark,
                    if (selected) lime else border)
                pen.text(c, upgrade.title, 55f, top + 18f, 17f, ink, true)
                pen.text(c, upgrade.upgrade.detail, 55f, top + 42f, 13f, muted)
                hits.add(Hit(RectF(39f, top, 361f, top + 61f)) { chooseDefenseUpgrade(upgrade) })
            }
            return
        }
        val paused = defense.phase == DefensePhase.PAUSED
        val title = when (defense.phase) {
            DefensePhase.WON -> "防线守住了"
            DefensePhase.LOST -> "防线失守"
            DefensePhase.TIMED_OUT -> "时间到"
            else -> "守线已暂停"
        }
        pen.box(c, 24f, y - 124f, 376f, y + 129f, 16f, panel, border)
        pen.text(c, title, 200f, y - 78f, 34f, ink, true, true)
        val recap = if (paused) "第 ${defense.wave} 波 · 剩余 ${defense.hearts} 颗心"
            else "守住 ${defense.wavesCleared} 波 · 击破 ${defense.kills}"
        pen.text(c, recap, 200f, y - 32f, 15f, muted, center = true)
        button(c, 48f, y - 1f, 352f, y + 52f, if (paused) "继续守线" else "再来一局", true) {
            if (paused) resumeDefense() else launchDefense()
        }
        button(c, 48f, y + 65f, 352f, y + 107f, "返回选关", action = ::openDefenseLevels)
    }

    private fun home(c: Canvas) {
        val top = maxOf(safeTop / scale + 40, h * .10f)
        pen.text(c, "零号突围", 25f, top + 34, 55f, ink, true)
        pen.text(c, "守线肉鸽", 28f, top + 81, 21f, lime, true)
        pen.text(c, "3 分钟 · 8 波敌袭 · 局内随机强化", 28f, top + 113, 15f, muted)
        val end = h - maxOf(safeBottom / scale + 10f, 27f)
        pen.gradient(c, end - 174, end + 27, 0x00122025, 0xff122025.toInt())
        if (defenseBest > 0 || defenseKills > 0) {
            pen.text(c, "最佳守住 $defenseBest 波 · 最多击破 $defenseKills", 200f, end - 130, 14f, muted, true, true)
        }
        button(c, 24f, end - 109, 376f, end - 55, "开始守线", true, ::openDefenseLevels)
        button(c, 24f, end - 44, 260f, end, "经典关卡") { screen = Screen.LEVELS }
        button(c, 270f, end - 44, 376f, end, if (haptics) "震动开" else "震动关") {
            haptics = !haptics
            prefs.edit().putBoolean("haptics", haptics).apply()
        }
    }

    private fun openDefenseLevels() {
        screen = Screen.DEFENSE_LEVELS
        requestFocus()
        invalidate()
    }

    private fun defenseLevels(c: Canvas) {
        val top = defenseTop()
        val bottom = h - maxOf(safeBottom / scale + 12f, 23f)
        pen.box(c, 0f, 0f, WIDTH, h, 0f, 0xec0f1c23.toInt())
        button(c, 24f, top, 105f, top + 42f, "返回") { screen = Screen.HOME }
        pen.text(c, "守线关卡", 24f, top + 79f, 34f, ink, true)
        val firstRow = top + 114f
        val rowHeight = minOf(76f, (bottom - firstRow - 156f) / DefenseStage.entries.size)
        for (stage in DefenseStage.entries) {
            val y = firstRow + stage.ordinal * rowHeight
            val locked = stage.ordinal > defenseUnlocked
            val selected = stage == defenseStage
            pen.box(c, 24f, y, 376f, y + rowHeight - 8f, 10f,
                if (selected) 0xff2e4137.toInt() else panel, if (selected) lime else border)
            pen.text(c, stage.title, 42f, y + (rowHeight - 8f) * .32f, 18f, if (locked) muted else ink, true)
            pen.text(c, stage.detail, 42f, y + (rowHeight - 8f) * .72f, 13f, muted)
            if (locked || selected) {
                pen.text(c, if (locked) "未解锁" else "已选择", 326f, y + (rowHeight - 8f) * .5f,
                    13f, if (selected) lime else muted, true, true)
            }
            if (!locked) hits += Hit(RectF(24f, y, 376f, y + rowHeight - 8f)) { defenseStage = stage }
        }
        val sliderY = firstRow + rowHeight * DefenseStage.entries.size + 49f
        pen.text(c, "怪物数量", 26f, sliderY - 30f, 18f, ink, true)
        pen.text(c, "$monsterDensity%", 346f, sliderY - 30f, 21f, lime, true, true)
        densityBounds.set(26f, sliderY - 18f, 374f, sliderY + 18f)
        val left = densityBounds.left + 12f
        val right = densityBounds.right - 12f
        val fraction = (monsterDensity - DEFENSE_MIN_DENSITY).toFloat() / (DEFENSE_MAX_DENSITY - DEFENSE_MIN_DENSITY)
        val thumb = left + (right - left) * fraction
        pen.line(c, left, sliderY, right, sliderY, 5f, border)
        pen.line(c, left, sliderY, thumb, sliderY, 5f, lime)
        pen.circle(c, thumb, sliderY, 9f, lime)
        pen.text(c, "$DEFENSE_MIN_DENSITY%", left, sliderY + 23f, 12f, muted, center = true)
        pen.text(c, "$DEFENSE_MAX_DENSITY%", right, sliderY + 23f, 12f, muted, center = true)
        button(c, 24f, bottom - 58f, 376f, bottom, "开始战斗", true, ::launchDefense)
    }

    private fun levels(c: Canvas) {
        pen.box(c, 0f, 0f, WIDTH, h, 0f, 0xe9112023.toInt())
        val top = maxOf(safeTop / scale + 12, 32f)
        button(c, 24f, top, 115f, top + 46, "返回") { screen = Screen.HOME }
        pen.text(c, "经典关卡", 24f, top + 83, 30f, ink, true)
        PlayMode.entries.forEachIndexed { index, option ->
            val left = 24f + 119f * index
            button(c, left, top + 111f, left + 113f, top + 149f, option.label, option == mode) {
                selectMode(option)
            }
        }
        val height = min(76f, (h - top - 216) / 5)
        val unlocked = unlocked(mode)
        stages.forEachIndexed { index, item ->
            val y = top + 167 + index * (height + 9f)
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
        pen.gradient(c, 0f, top + 188, 0xff14232a.toInt(), 0x0014232a)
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
        statChip(c, GateStat.PIERCE, "+${run.pierce}", 263f, top + 109)
        statChip(c, GateStat.BURN, run.burn.toString(), 21f, top + 139)
        statChip(c, GateStat.ARMOR, run.armor.toString(), 142f, top + 139)
        if (run.hasPet) {
            pen.box(c, 263f, top + 139, 377f, top + 164, 5f, 0xe6192d35.toInt(), rescueColor)
            pen.text(c, "侦察犬已救援", 320f, top + 151.5f, 13f, rescueColor, true, true)
        }
        val hint = when {
            run.distance >= run.bossApproachAt && run.bossHp > 0 -> "对准高亮中线，击破机械守卫"
            run.distance < run.rows.first().at && run.mode == PlayMode.PURE -> "穿过人数 +1 的门，再回到路中央"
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
        pen.text(c, value, x + 89f, y + 12.5f, 15f, ink, true, true)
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

    fun ring(c: Canvas, x: Float, y: Float, radiusX: Float, radiusY: Float, weight: Float, color: Int) {
        paint.color = color
        paint.strokeWidth = weight
        paint.style = Paint.Style.STROKE
        c.drawOval(x - radiusX, y - radiusY, x + radiusX, y + radiusY, paint)
        paint.style = Paint.Style.FILL
    }

    fun heart(c: Canvas, x: Float, y: Float, color: Int) {
        path.rewind()
        path.moveTo(x, y + 7f)
        path.cubicTo(x - 17f, y - 3f, x - 5f, y - 12f, x, y - 5f)
        path.cubicTo(x + 5f, y - 12f, x + 17f, y - 3f, x, y + 7f)
        path.close()
        paint.color = color
        c.drawPath(path, paint)
    }
}
