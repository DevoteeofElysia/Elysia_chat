package io.github.devoteeofelysia.companion.pet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.MainActivity
import io.github.devoteeofelysia.companion.R
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 爱莉希雅全局悬浮桌宠前台服务：
 * - 物理感：抓起→晃动挣扎→放下→自由落体→落地挤压回弹 + 悠闲秋千轻晃/自由漫步；
 * - 完整手势 + 冷却：单击、双击、长按（快捷面板）、拖拽、快速划过抚摸、连续点击；
 * - 气泡窗口紧贴人物外缘零遮挡（FLAG_NOT_TOUCHABLE 不拦截游戏操作，自动避让屏幕边缘）；
 * - 支持好感度/心情值/深夜时间感知、应用内聊天与提醒联动、偏好设置实时热更新。
 */
class ElysiaPetOverlayService : Service() {

    private enum class MotionState { IDLE, GRABBED, FALLING, BOUNCING }

    private lateinit var wm: WindowManager
    private lateinit var store: PetStore
    private val dialogue = PetDialogueEngine()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var petView: ElysiaPetView? = null
    private var petParams: WindowManager.LayoutParams? = null

    private var bubbleView: LinearLayout? = null
    private var bubbleTextView: TextView? = null
    private var bubbleMetaView: TextView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var menuView: View? = null
    private var menuParams: WindowManager.LayoutParams? = null

    private var config: PetConfig = PetConfig()
    private var petState: PetState = PetState()

    // 物理与动画状态
    private var motion = MotionState.IDLE
    private var posX = 0f
    private var posY = 0f
    private var velX = 0f
    private var velY = 0f
    private var animTime = 0f
    private var bounceTime = 0f
    private var heartTime = -1f
    private var tuckedAtEdge = false
    private var tempPoseRevertAt = 0L

    // 手势与冷却
    private var touchSlop = 16
    private var downRawX = 0f
    private var downRawY = 0f
    private var downWinX = 0f
    private var downWinY = 0f
    private var lastRawX = 0f
    private var dragging = false
    private var strokeAccum = 0f
    private var strokeSignChanges = 0
    private var lastDxSign = 0
    private var strokeTriggeredInGesture = false
    private var longPressTriggered = false

    private var lastTapAt = 0L
    private var rapidTapCount = 0
    private var rapidTapWindowStart = 0L
    private var lastSingleTapCooldown = 0L
    private var lastDoubleTapCooldown = 0L
    private var lastStrokeCooldown = 0L
    private var lastRapidCooldown = 0L
    private var lastIdleBubbleAt = 0L
    private var bubbleHideAt = 0L

    private val pendingSingleTap = Runnable {
        handleSingleTap()
    }

    private val pendingLongPress = Runnable {
        if (!dragging && !strokeTriggeredInGesture) {
            longPressTriggered = true
            showQuickMenu()
        }
    }

    private val frameTick = object : Runnable {
        override fun run() {
            stepPhysics(1f / 60f)
            mainHandler.postDelayed(this, 16L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        store = (application as CompanionApp).container.petStore
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        config = store.config.value
        petState = store.refreshDecay()

        ensureForeground()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        setupPetWindow()
        setupBubbleWindow()

        scope.launch {
            store.config.collect { next ->
                config = next
                if (!next.enabled) {
                    stopSelf()
                } else {
                    applyConfigToWindow()
                }
            }
        }
        scope.launch {
            store.state.collect { next ->
                petState = next
                petView?.pose = next.pose
            }
        }

        lastIdleBubbleAt = System.currentTimeMillis()
        mainHandler.post(frameTick)
        showBubble("嗨，粉色妖精小姐来陪你啦♪", 3600L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_APP_EVENT -> {
                val triggerName = intent.getStringExtra(EXTRA_TRIGGER) ?: return START_STICKY
                val trigger = runCatching { PetTrigger.valueOf(triggerName) }.getOrNull() ?: return START_STICKY
                handleAppLinkedEvent(trigger)
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clampPosition(allowEdge = config.allowOffscreenEdge)
        updateWindowPosition()
        updateBubblePosition()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
        removeQuickMenu()
        bubbleView?.let { runCatching { wm.removeView(it) } }
        petView?.let { runCatching { wm.removeView(it) } }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------------------------------------------------------------- 窗口创建与配置

    private fun screenSize(): Pair<Int, Int> {
        val bounds = wm.currentWindowMetrics.bounds
        return bounds.width() to bounds.height()
    }

    private fun petWindowSizePx(): Pair<Int, Int> {
        val d = resources.displayMetrics.density
        val w = (128f * config.scale * d).roundToInt().coerceIn(72, 460)
        val h = (176f * config.scale * d).roundToInt().coerceIn(96, 620)
        return w to h
    }

    private fun setupPetWindow() {
        val (sw, sh) = screenSize()
        val (pw, ph) = petWindowSizePx()
        posX = (sw - pw - dp(12)).toFloat().coerceAtLeast(0f)
        posY = (sh - ph - dp(96)).toFloat().coerceAtLeast(dp(64).toFloat())

        val view = ElysiaPetView(this).apply {
            pose = petState.pose
            spriteAlpha = config.alpha
            setOnTouchListener { _, event -> handleTouch(event) }
        }
        val params = WindowManager.LayoutParams(
            pw,
            ph,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = posX.roundToInt()
            y = posY.roundToInt()
        }
        petView = view
        petParams = params
        wm.addView(view, params)
    }

    private fun setupBubbleWindow() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padH = dp(12)
            val padV = dp(8)
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.argb(246, 255, 249, 253))
                setStroke(dp(1.5f), Color.argb(210, 235, 128, 176))
            }
            elevation = dp(6).toFloat()
            visibility = View.GONE
        }
        val textTv = TextView(this).apply {
            setTextColor(Color.rgb(54, 30, 62))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxWidth = dp(215)
        }
        val metaTv = TextView(this).apply {
            setTextColor(Color.rgb(180, 90, 142))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setPadding(0, dp(3), 0, 0)
        }
        container.addView(textTv)
        container.addView(metaTv)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }

        bubbleView = container
        bubbleTextView = textTv
        bubbleMetaView = metaTv
        bubbleParams = params
        wm.addView(container, params)
    }

    private fun applyConfigToWindow() {
        val v = petView ?: return
        val p = petParams ?: return
        val (pw, ph) = petWindowSizePx()
        p.width = pw
        p.height = ph
        v.spriteAlpha = if (tuckedAtEdge) (config.alpha * 0.65f) else config.alpha
        clampPosition(allowEdge = config.allowOffscreenEdge)
        p.x = posX.roundToInt()
        p.y = posY.roundToInt()
        runCatching { wm.updateViewLayout(v, p) }
        updateBubblePosition()
    }

    // ---------------------------------------------------------------- 60fps 物理与动画循环

    private fun stepPhysics(dt: Float) {
        val v = petView ?: return
        val now = System.currentTimeMillis()
        val spd = config.speed.coerceIn(0.5f, 1.8f)
        animTime += dt * spd

        // 临时吹喇叭庆祝姿态到期后优雅切回秋千态
        if (tempPoseRevertAt > 0L && now >= tempPoseRevertAt) {
            tempPoseRevertAt = 0L
            store.setPose(PetState.POSE_SWING)
        }

        // 气泡定时自动淡出
        if (bubbleHideAt > 0L && now >= bubbleHideAt) {
            bubbleHideAt = 0L
            bubbleView?.visibility = View.GONE
        }

        // 飘心特效进度
        if (heartTime >= 0f) {
            heartTime += dt * 1.25f
            v.heartEffectProgress = if (heartTime <= 1f) heartTime else -1f
            if (heartTime > 1f) heartTime = -1f
        }

        // 深夜困倦感知
        val sleepy = config.nightSenseEnabled && dialogue.isLateNight()
        v.sleepyMode = sleepy
        if (sleepy) v.zzzPhase += dt * 0.45f

        val (sw, sh) = screenSize()
        val (pw, ph) = petWindowSizePx()
        val floorY = (sh - ph - dp(28)).toFloat().coerceAtLeast(dp(48).toFloat())

        when (motion) {
            MotionState.IDLE -> {
                val moodBoost = if (petState.mood >= 85) 1.25f else if (petState.mood < 50 || sleepy) 0.55f else 1.0f
                v.animScaleX = 1f
                v.animScaleY = 1f
                v.animRotationDeg = sin(animTime * 2.4f * moodBoost) * (if (sleepy) 2.5f else 4.8f)
                v.animOffsetY = sin(animTime * 2.0f * moodBoost) * dp(2.5f)

                // 非贴边、非横屏游戏遮挡、非学习静默监督时偶尔柔和自言自语（间隔 45s）
                val isLandscape = sw > sh
                if (!tuckedAtEdge && !studyQuietMode && !(config.gameSafeMode && isLandscape) && now - lastIdleBubbleAt > 45_000L) {
                    lastIdleBubbleAt = now
                    petState = store.refreshDecay(now)
                    showBubble(dialogue.pick(PetTrigger.IDLE, petState, config.nightSenseEnabled, now), 4200L)
                }
            }

            MotionState.GRABBED -> {
                // 抓起挣扎：左右高频摆动 + 轻微竖向拉长
                v.animScaleX = 0.94f
                v.animScaleY = 1.07f
                v.animRotationDeg = sin(animTime * 20f) * 14f
                v.animOffsetY = 0f
            }

            MotionState.FALLING -> {
                val gravity = 2800f * spd * resources.displayMetrics.density / 2.75f
                velY += gravity * dt
                posX += velX * dt
                posY += velY * dt
                velX *= 0.96f

                val stretch = (velY / 1800f).coerceIn(0f, 0.11f)
                v.animScaleX = 1f - stretch * 0.55f
                v.animScaleY = 1f + stretch
                v.animRotationDeg = (velX / 90f).coerceIn(-10f, 10f)
                v.animOffsetY = 0f

                clampXOnly(allowEdge = config.allowOffscreenEdge)
                if (posY >= floorY) {
                    posY = floorY
                    velY = 0f
                    velX = 0f
                    motion = MotionState.BOUNCING
                    bounceTime = 0f
                    // 落地反馈
                    showBubble(dialogue.pick(PetTrigger.LAND_BOUNCE, petState, config.nightSenseEnabled), 2800L)
                }
                updateWindowPosition()
                updateBubblePosition()
            }

            MotionState.BOUNCING -> {
                bounceTime += dt * 4.2f * spd
                if (bounceTime >= 1f) {
                    motion = MotionState.IDLE
                    v.animScaleX = 1f
                    v.animScaleY = 1f
                    v.animRotationDeg = 0f
                } else {
                    // 经典阻尼弹性曲线：瞬间挤压 (1.22, 0.78) → 过冲拉长 (0.93, 1.08) → 稳定收敛
                    val damp = kotlin.math.exp(-bounceTime * 4.2f)
                    val wave = kotlin.math.cos(bounceTime * 9.5f)
                    val delta = 0.24f * damp * wave
                    v.animScaleX = 1f + delta
                    v.animScaleY = 1f - delta * 0.92f
                    v.animRotationDeg = 0f
                }
            }
        }

        v.invalidate()
    }

    // ---------------------------------------------------------------- 全套手势识别与交互冷却

    private fun handleTouch(event: MotionEvent): Boolean {
        val now = System.currentTimeMillis()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeQuickMenu()
                downRawX = event.rawX
                downRawY = event.rawY
                downWinX = posX
                downWinY = posY
                lastRawX = event.rawX
                dragging = false
                strokeAccum = 0f
                strokeSignChanges = 0
                lastDxSign = 0
                strokeTriggeredInGesture = false
                longPressTriggered = false
                mainHandler.postDelayed(pendingLongPress, 500L)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dxTotal = event.rawX - downRawX
                val dyTotal = event.rawY - downRawY
                val dist = hypot(dxTotal, dyTotal)

                // 快速划过抚摸检测（水平来回轻拂，未大幅拖走）
                if (!dragging && !longPressTriggered && config.strokeEnabled && abs(dyTotal) < dp(42)) {
                    val stepDx = event.rawX - lastRawX
                    lastRawX = event.rawX
                    if (abs(stepDx) > 3f) {
                        val sign = if (stepDx > 0) 1 else -1
                        if (lastDxSign != 0 && sign != lastDxSign) strokeSignChanges++
                        lastDxSign = sign
                        strokeAccum += abs(stepDx)
                        if (!strokeTriggeredInGesture && strokeSignChanges >= 1 && strokeAccum >= dp(56)) {
                            strokeTriggeredInGesture = true
                            mainHandler.removeCallbacks(pendingLongPress)
                            handleStroke(now)
                            return true
                        }
                    }
                }

                if (!dragging && !strokeTriggeredInGesture && !longPressTriggered && dist > touchSlop * 1.4f) {
                    dragging = true
                    tuckedAtEdge = false
                    petView?.spriteAlpha = config.alpha
                    mainHandler.removeCallbacks(pendingLongPress)
                    mainHandler.removeCallbacks(pendingSingleTap)
                    if (config.physicsEnabled) {
                        motion = MotionState.GRABBED
                        showBubble(dialogue.pick(PetTrigger.GRAB_STRUGGLE, petState, config.nightSenseEnabled, now), 2400L)
                    }
                }

                if (dragging) {
                    posX = downWinX + dxTotal
                    posY = downWinY + dyTotal
                    clampPosition(allowEdge = config.allowOffscreenEdge)
                    updateWindowPosition()
                    updateBubblePosition()
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                mainHandler.removeCallbacks(pendingLongPress)
                if (dragging) {
                    dragging = false
                    val (sw, _) = screenSize()
                    val (pw, _) = petWindowSizePx()
                    // 若开启穿屏且拖到边缘，自动半身轻靠边休息
                    if (config.allowOffscreenEdge && (posX < -pw * 0.2f || posX > sw - pw * 0.8f)) {
                        tuckedAtEdge = true
                        petView?.spriteAlpha = config.alpha * 0.65f
                        motion = MotionState.IDLE
                        updateWindowPosition()
                        return true
                    }
                    if (config.physicsEnabled) {
                        // 拖拽到哪里就停在哪里，原地做一次软弹挤压回稳，不再掉到底部
                        velX = 0f
                        velY = 0f
                        motion = MotionState.BOUNCING
                        bounceTime = 0.12f
                        showBubble(dialogue.pick(PetTrigger.LAND_BOUNCE, petState, config.nightSenseEnabled), 2600L)
                    } else {
                        motion = MotionState.IDLE
                    }
                    return true
                }

                if (strokeTriggeredInGesture || longPressTriggered) return true

                // 若处于贴边半隐态，轻点立刻滑出唤醒
                if (tuckedAtEdge) {
                    wakeFromEdge()
                    return true
                }

                // 连续点击统计（2.2s 内 >= 4 次）
                if (config.multiTapEnabled) {
                    if (now - rapidTapWindowStart > 2200L) {
                        rapidTapWindowStart = now
                        rapidTapCount = 1
                    } else {
                        rapidTapCount++
                    }
                    if (rapidTapCount >= 4) {
                        mainHandler.removeCallbacks(pendingSingleTap)
                        rapidTapCount = 0
                        handleRapidTap(now)
                        return true
                    }
                }

                // 双击 vs 单击判定
                if (now - lastTapAt <= 260L) {
                    mainHandler.removeCallbacks(pendingSingleTap)
                    lastTapAt = 0L
                    handleDoubleTap(now)
                } else {
                    lastTapAt = now
                    mainHandler.postDelayed(pendingSingleTap, 250L)
                }
                return true
            }
        }
        return false
    }

    private fun handleSingleTap() {
        val now = System.currentTimeMillis()
        if (now - lastSingleTapCooldown < 1200L) return
        lastSingleTapCooldown = now

        val res = store.applyInteraction(affectionDelta = 2, moodDelta = 3, now = now)
        petState = res.state
        motion = MotionState.BOUNCING
        bounceTime = 0.28f
        if (res.leveledUp) {
            triggerLevelUpCelebration(res)
        } else {
            showBubble(dialogue.pick(PetTrigger.SINGLE_TAP, petState, config.nightSenseEnabled, now), 3400L)
        }
    }

    private fun handleDoubleTap(now: Long) {
        if (now - lastDoubleTapCooldown < 1500L) return
        lastDoubleTapCooldown = now

        val nextPose = store.togglePose()
        val res = store.applyInteraction(affectionDelta = 2, moodDelta = 4, now = now)
        petState = res.state
        petView?.pose = nextPose
        motion = MotionState.BOUNCING
        bounceTime = 0.15f
        if (nextPose == PetState.POSE_TRUMPET) heartTime = 0f
        if (res.leveledUp) {
            triggerLevelUpCelebration(res)
        } else {
            showBubble(dialogue.pick(PetTrigger.DOUBLE_TAP, petState, config.nightSenseEnabled, now), 3600L)
        }
    }

    private fun handleStroke(now: Long) {
        if (now - lastStrokeCooldown < 2500L) return
        lastStrokeCooldown = now

        heartTime = 0f
        val res = store.applyInteraction(affectionDelta = 3, moodDelta = 6, now = now)
        petState = res.state
        motion = MotionState.BOUNCING
        bounceTime = 0.35f
        if (res.leveledUp) {
            triggerLevelUpCelebration(res)
        } else {
            showBubble(dialogue.pick(PetTrigger.STROKE, petState, config.nightSenseEnabled, now), 3600L)
        }
    }

    private fun handleRapidTap(now: Long) {
        if (now - lastRapidCooldown < 4000L) return
        lastRapidCooldown = now

        val res = store.applyInteraction(affectionDelta = 0, moodDelta = -3, now = now)
        petState = res.state
        motion = MotionState.BOUNCING
        bounceTime = 0.05f
        showBubble(dialogue.pick(PetTrigger.RAPID_TAP, petState, config.nightSenseEnabled, now), 3500L)
    }

    private fun handleAppLinkedEvent(trigger: PetTrigger) {
        if (!config.appEventLinkEnabled) return
        val now = System.currentTimeMillis()
        val affDelta = when (trigger) {
            PetTrigger.STUDY_COMPLETE -> 0 // 学习完成奖励已在 StudyMonitorService 精确结算
            PetTrigger.STUDY_CAUGHT -> 0
            else -> 4
        }
        val moodDelta = when (trigger) {
            PetTrigger.STUDY_COMPLETE -> 12
            PetTrigger.STUDY_CAUGHT -> -1
            else -> 5
        }
        val res = store.applyInteraction(affectionDelta = affDelta, moodDelta = moodDelta, now = now)
        petState = res.state
        if (trigger != PetTrigger.STUDY_CAUGHT) {
            store.setPose(PetState.POSE_TRUMPET)
            tempPoseRevertAt = now + 5500L
            heartTime = 0f
        }
        motion = MotionState.BOUNCING
        bounceTime = 0.15f
        if (res.leveledUp) {
            triggerLevelUpCelebration(res)
        } else {
            showBubble(dialogue.pick(trigger, petState, config.nightSenseEnabled, now), 4200L)
        }
    }

    private fun triggerLevelUpCelebration(res: PetDeltaResult) {
        store.setPose(PetState.POSE_TRUMPET)
        tempPoseRevertAt = System.currentTimeMillis() + 6500L
        heartTime = 0f
        motion = MotionState.BOUNCING
        bounceTime = 0.05f
        showBubble(dialogue.pick(PetTrigger.LEVEL_UP, res.state, config.nightSenseEnabled), 5500L)
    }

    private fun wakeFromEdge() {
        val (sw, _) = screenSize()
        val (pw, _) = petWindowSizePx()
        tuckedAtEdge = false
        petView?.spriteAlpha = config.alpha
        posX = if (posX < sw / 2f) dp(12).toFloat() else (sw - pw - dp(12)).toFloat()
        updateWindowPosition()
        showBubble("我出来啦♪ 刚才在边上乖乖看着你哦。", 3000L)
    }

    // ---------------------------------------------------------------- 气泡零遮挡与长按快捷面板

    private fun showBubble(text: String, durationMs: Long) {
        val bv = bubbleView ?: return
        bubbleTextView?.text = text
        val nightTag = if (config.nightSenseEnabled && dialogue.isLateNight()) " · ☾困意" else ""
        bubbleMetaView?.text = "♥ Lv.${petState.level} ${petState.levelTitle} · 心情 ${petState.mood}$nightTag"
        bv.visibility = View.VISIBLE
        bubbleHideAt = System.currentTimeMillis() + durationMs
        updateBubblePosition()
    }

    private fun updateBubblePosition() {
        val bv = bubbleView ?: return
        val bp = bubbleParams ?: return
        if (bv.visibility != View.VISIBLE) return

        val (sw, sh) = screenSize()
        val (pw, ph) = petWindowSizePx()

        // 游戏防遮挡：横屏时缩窄气泡宽度，减少屏幕占用
        val isLandscape = sw > sh
        bubbleTextView?.maxWidth = if (config.gameSafeMode && isLandscape) dp(165) else dp(215)

        bv.measure(
            View.MeasureSpec.makeMeasureSpec(sw - dp(24), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(sh / 2, View.MeasureSpec.AT_MOST),
        )
        val bw = bv.measuredWidth.coerceAtLeast(dp(110))
        val bh = bv.measuredHeight.coerceAtLeast(dp(44))

        // 紧贴人物头顶外缘 8dp（绝不与人物重叠），若顶到顶部安全区则自动翻到人物下方
        val gap = dp(8)
        val centerX = posX + pw * 0.5f
        val bx = (centerX - bw * 0.5f).roundToInt().coerceIn(dp(10), (sw - bw - dp(10)).coerceAtLeast(dp(10)))
        val aboveY = posY.roundToInt() - bh - gap
        val by = if (aboveY >= dp(36)) {
            aboveY
        } else {
            (posY.roundToInt() + ph + gap).coerceAtMost((sh - bh - dp(24)).coerceAtLeast(dp(36)))
        }

        bp.x = bx
        bp.y = by
        runCatching { wm.updateViewLayout(bv, bp) }
    }

    private fun showQuickMenu() {
        removeQuickMenu()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(14)
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.argb(250, 255, 250, 253))
                setStroke(dp(1.5f), Color.argb(220, 232, 126, 174))
            }
            elevation = dp(10).toFloat()
        }

        val title = TextView(this).apply {
            text = "♪ 粉色妖精桌宠面板 ♪"
            setTextColor(Color.rgb(52, 29, 59))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            paint.isFakeBoldText = true
        }
        val stats = TextView(this).apply {
            val nextInfo = if (petState.level < 5) "${petState.affection}/${petState.nextLevelThreshold}" else "${petState.affection} MAX"
            text = "♥ Lv.${petState.level} ${petState.levelTitle} ($nextInfo)  ·  心情 ${petState.mood} (${petState.moodLabel})"
            setTextColor(Color.rgb(156, 82, 128))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, dp(4), 0, dp(10))
        }
        panel.addView(title)
        panel.addView(stats)

        fun addBtn(label: String, primary: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
            val tv = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(9), dp(12), dp(9))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                paint.isFakeBoldText = true
                setTextColor(
                    when {
                        primary -> Color.WHITE
                        danger -> Color.rgb(180, 50, 88)
                        else -> Color.rgb(68, 37, 77)
                    }
                )
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    when {
                        primary -> setColor(Color.rgb(232, 116, 168))
                        danger -> setColor(Color.argb(38, 224, 92, 128))
                        else -> {
                            setColor(Color.argb(42, 232, 168, 212))
                            setStroke(dp(1), Color.argb(90, 224, 114, 158))
                        }
                    }
                }
                setOnClickListener {
                    removeQuickMenu()
                    onClick()
                }
            }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(6)
            panel.addView(tv, lp)
        }

        addBtn("打开聊天窗口 ♪", primary = true) {
            val launch = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(launch)
        }
        addBtn("切换秋千 / 吹喇叭姿态") {
            val pose = store.togglePose()
            petView?.pose = pose
            showBubble(if (pose == PetState.POSE_TRUMPET) "叭叭——！吹响爱莉的小喇叭♪" else "坐回金色小秋千晃呀晃♪", 3000L)
        }
        addBtn(if (tuckedAtEdge) "从边缘唤醒爱莉" else "贴边半隐休息") {
            if (tuckedAtEdge) {
                wakeFromEdge()
            } else {
                val (sw, _) = screenSize()
                val (pw, _) = petWindowSizePx()
                tuckedAtEdge = true
                posX = if (posX < sw / 2f) -pw * 0.45f else sw - pw * 0.55f
                petView?.spriteAlpha = config.alpha * 0.65f
                updateWindowPosition()
                bubbleView?.visibility = View.GONE
            }
        }
        addBtn(if (config.gameSafeMode) "游戏防遮挡：已开启 ✓" else "游戏防遮挡：已关闭") {
            val next = store.updateConfig { it.copy(gameSafeMode = !it.gameSafeMode) }
            showBubble(if (next.gameSafeMode) "已开启游戏防遮挡，绝不挡住操作哦♪" else "已关闭游戏防遮挡。", 2600L)
        }
        addBtn("暂时收起桌宠", danger = true) {
            store.updateConfig { it.copy(enabled = false) }
            stopSelf()
        }
        addBtn("关闭面板") {}

        val params = WindowManager.LayoutParams(
            dp(248),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
        }
        panel.setOnTouchListener { _, ev ->
            if (ev.action == MotionEvent.ACTION_OUTSIDE) {
                removeQuickMenu()
                true
            } else {
                false
            }
        }

        menuView = panel
        menuParams = params
        wm.addView(panel, params)
    }

    private fun removeQuickMenu() {
        menuView?.let { runCatching { wm.removeView(it) } }
        menuView = null
        menuParams = null
    }

    // ---------------------------------------------------------------- 工具方法

    private fun clampXOnly(allowEdge: Boolean) {
        val (sw, _) = screenSize()
        val (pw, _) = petWindowSizePx()
        val minX = if (allowEdge) -pw * 0.48f else 0f
        val maxX = if (allowEdge) sw - pw * 0.52f else (sw - pw).toFloat()
        posX = posX.coerceIn(minX, maxX.coerceAtLeast(minX))
    }

    private fun clampPosition(allowEdge: Boolean) {
        clampXOnly(allowEdge)
        val (_, sh) = screenSize()
        val (_, ph) = petWindowSizePx()
        val minY = dp(24).toFloat()
        val maxY = (sh - ph - dp(20)).toFloat().coerceAtLeast(minY)
        posY = posY.coerceIn(minY, maxY)
    }

    private fun updateWindowPosition() {
        val v = petView ?: return
        val p = petParams ?: return
        p.x = posX.roundToInt()
        p.y = posY.roundToInt()
        runCatching { wm.updateViewLayout(v, p) }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).roundToInt()

    private fun ensureForeground() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "爱莉希雅悬浮桌宠",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "保持爱莉希雅桌宠在屏幕边缘温柔陪伴"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ElysiaPetOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("爱莉希雅桌宠陪伴中 ♪")
            .setContentText("长按爱莉可呼出快捷面板，点击这里回到聊天")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "收起桌宠", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    companion object {
        private const val CHANNEL_ID = "elysia_pet_overlay"
        private const val NOTIF_ID = 4101
        private const val ACTION_STOP = "io.github.devoteeofelysia.pet.STOP"
        private const val ACTION_APP_EVENT = "io.github.devoteeofelysia.pet.APP_EVENT"
        private const val EXTRA_TRIGGER = "trigger"

        @Volatile
        private var studyQuietMode: Boolean = false

        fun setStudyQuietMode(quiet: Boolean) {
            studyQuietMode = quiet
        }

        fun syncRunningState(context: Context, enabled: Boolean) {
            val appCtx = context.applicationContext
            if (enabled && Settings.canDrawOverlays(appCtx)) {
                val intent = Intent(appCtx, ElysiaPetOverlayService::class.java)
                appCtx.startForegroundService(intent)
            } else {
                appCtx.stopService(Intent(appCtx, ElysiaPetOverlayService::class.java))
            }
        }

        fun notifyAppEvent(context: Context, trigger: PetTrigger) {
            val appCtx = context.applicationContext
            val store = (appCtx as? CompanionApp)?.container?.petStore ?: return
            val cfg = store.config.value
            if (!cfg.enabled || !cfg.appEventLinkEnabled || !Settings.canDrawOverlays(appCtx)) return
            val intent = Intent(appCtx, ElysiaPetOverlayService::class.java).apply {
                action = ACTION_APP_EVENT
                putExtra(EXTRA_TRIGGER, trigger.name)
            }
            runCatching { appCtx.startService(intent) }
        }
    }
}
