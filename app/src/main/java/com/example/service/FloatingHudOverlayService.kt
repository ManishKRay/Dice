package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

data class HudOverlaySnapshot(
    val balance: Double = 0.0,
    val coinSymbol: String = "USDT",
    val profit: Double = 0.0,
    val wins: Int = 0,
    val losses: Int = 0,
    val streakText: String = "0",
    val lastRollText: String = "--",
    val lastRollWin: Boolean = false,
    val anyRunning: Boolean = false,
    val isPlayBlocked: Boolean = false,
    val opacity: Float = 0.94f,
    val startMinimized: Boolean = false,
)

sealed class HudOverlayAction {
    data object QuickBetOrStop : HudOverlayAction()
    data object CloseHud : HudOverlayAction()
}

object FloatingHudOverlayBridge {
    private val _snapshot = MutableStateFlow(HudOverlaySnapshot())
    val snapshot: StateFlow<HudOverlaySnapshot> = _snapshot.asStateFlow()

    private val _actions = MutableSharedFlow<HudOverlayAction>(extraBufferCapacity = 8)
    val actions: SharedFlow<HudOverlayAction> = _actions.asSharedFlow()

    private val _isOverlayRunning = MutableStateFlow(false)
    val isOverlayRunning: StateFlow<Boolean> = _isOverlayRunning.asStateFlow()

    fun updateSnapshot(next: HudOverlaySnapshot) {
        _snapshot.value = next
    }

    fun emitAction(action: HudOverlayAction) {
        _actions.tryEmit(action)
    }

    internal fun setOverlayRunning(running: Boolean) {
        _isOverlayRunning.value = running
    }
}

/**
 * System-wide Foreground Floating Icon & Mini-HUD Overlay Service using Android WindowManager
 * (`TYPE_APPLICATION_OVERLAY` on API 26+) and `specialUse` Foreground Service so the draggable
 * DiceBot Floating Icon and expandable Mini-HUD stay alive over ANY Android app.
 */
class FloatingHudOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isMinimized = false
    private var lastAppliedStartMinimized: Boolean? = null

    private var expandedPanel: LinearLayout? = null
    private var bubbleContainer: FrameLayout? = null
    private var bubbleRingBackground: GradientDrawable? = null
    private var bubbleBadgeText: TextView? = null
    private var bubbleBadgeBg: GradientDrawable? = null
    private var titleText: TextView? = null
    private var balanceValueText: TextView? = null
    private var profitValueText: TextView? = null
    private var wlStreakText: TextView? = null
    private var lastRollPill: TextView? = null
    private var actionButton: TextView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        promoteToForeground()

        if (!canDrawOverlays(this)) {
            stopServiceCleanly()
            return
        }

        val initialSnap = FloatingHudOverlayBridge.snapshot.value
        isMinimized = initialSnap.startMinimized
        lastAppliedStartMinimized = initialSnap.startMinimized
        setupOverlayWindow()

        serviceScope.launch {
            FloatingHudOverlayBridge.snapshot.collect { snap ->
                bindSnapshot(snap)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val action = intent?.action
        if (action == ACTION_CLOSE_FROM_NOTIFICATION) {
            FloatingHudOverlayBridge.emitAction(HudOverlayAction.CloseHud)
            stopServiceCleanly()
            return START_NOT_STICKY
        }
        if (action == ACTION_STOP_HUD || !canDrawOverlays(this)) {
            stopServiceCleanly()
            return START_NOT_STICKY
        }

        promoteToForeground()
        if (rootView == null) {
            val snap = FloatingHudOverlayBridge.snapshot.value
            isMinimized = snap.startMinimized
            lastAppliedStartMinimized = snap.startMinimized
            setupOverlayWindow()
        } else {
            bindSnapshot(FloatingHudOverlayBridge.snapshot.value)
        }
        return START_STICKY
    }

    private fun promoteToForeground() {
        try {
            val notification = buildOverlayNotification()
            val fgType = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                else -> 0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
        } catch (_: Exception) {
            // Gracefully handle OEM restrictions without crashing
        }
    }

    private fun buildOverlayNotification(): Notification {
        val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(this, 2001, openIntent, pendingFlags)

        val closeIntent = Intent(this, FloatingHudOverlayService::class.java).apply {
            action = ACTION_CLOSE_FROM_NOTIFICATION
        }
        val closePending = PendingIntent.getService(this, 2002, closeIntent, pendingFlags)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("DiceBot Floating Icon & HUD Active")
            .setContentText("Floating over apps • Tap to open DiceBot")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, "Close HUD", closePending)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "DiceBot Floating Mini-HUD",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Keeps the Floating Icon & Mini-HUD visible over other apps."
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun setupOverlayWindow() {
        if (rootView != null) return
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        windowManager = wm

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val prefs = getSharedPreferences(PREFS_OVERLAY_POS, MODE_PRIVATE)
        val savedX = prefs.getInt(KEY_POS_X, dp(16))
        val savedY = prefs.getInt(KEY_POS_Y, dp(140))

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedX
            y = savedY
        }
        layoutParams = params

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // System-wide Floating DiceBot Icon Bubble (shows over any app, tap to expand Mini-HUD)
        val ringBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#F2141E27"))
            setStroke(dp(2.5f), Color.parseColor("#1475E1"))
        }
        bubbleRingBackground = ringBg

        val bubbleFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(58), dp(58))
            elevation = dp(8).toFloat()
        }

        val iconCircle = FrameLayout(this).apply {
            background = ringBg
            layoutParams = FrameLayout.LayoutParams(dp(54), dp(54), Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            setPadding(dp(7), dp(7), dp(7), dp(7))
        }

        val logoCircleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        val logoView = ImageView(this).apply {
            setImageResource(R.drawable.ic_dicebot_logo)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            background = logoCircleBg
            setPadding(dp(4), dp(4), dp(4), dp(4))
            contentDescription = "DiceBot Floating Icon"
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }
        iconCircle.addView(logoView)
        bubbleFrame.addView(iconCircle)

        val badgeBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8).toFloat()
            setColor(Color.parseColor("#1475E1"))
            setStroke(dp(1), Color.parseColor("#E0FFFFFF"))
        }
        bubbleBadgeBg = badgeBg

        val badgeTv = TextView(this).apply {
            text = "HUD"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(1), dp(5), dp(1))
            background = badgeBg
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            )
        }
        bubbleBadgeText = badgeTv
        bubbleFrame.addView(badgeTv)
        bubbleContainer = bubbleFrame

        // Expanded Floating Mini-HUD card
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#F0141E27"))
                setStroke(dp(1.5f), Color.parseColor("#1475E1"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(228), LinearLayout.LayoutParams.WRAP_CONTENT)
            elevation = dp(10).toFloat()
        }
        expandedPanel = card

        // Header row: Logo + Title + Open App + Minimize to Floating Icon + Close
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val miniLogo = ImageView(this).apply {
            setImageResource(R.drawable.ic_dicebot_logo)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
            setPadding(dp(2), dp(2), dp(2), dp(2))
            val lp = LinearLayout.LayoutParams(dp(20), dp(20))
            lp.marginEnd = dp(6)
            layoutParams = lp
        }
        val titleTv = TextView(this).apply {
            text = "DiceBot HUD"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleText = titleTv

        val openBtn = makeHeaderIconButton("↗") {
            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            try {
                startActivity(openIntent)
            } catch (_: Exception) {
            }
        }
        val minBtn = makeHeaderIconButton("—") {
            isMinimized = true
            applyMinimizedVisibility()
        }
        val closeBtn = makeHeaderIconButton("✕") {
            FloatingHudOverlayBridge.emitAction(HudOverlayAction.CloseHud)
            stopServiceCleanly()
        }

        headerRow.addView(miniLogo)
        headerRow.addView(titleTv)
        headerRow.addView(openBtn)
        headerRow.addView(minBtn)
        headerRow.addView(closeBtn)
        card.addView(headerRow)

        // Balance row
        val balValue = makeStatValueView(Color.WHITE)
        balanceValueText = balValue
        card.addView(makeStatRow("Bal", balValue))

        // Profit row (always non-red steady green per user requirement!)
        val profValue = makeStatValueView(Color.parseColor("#00E701"))
        profitValueText = profValue
        card.addView(makeStatRow("Profit", profValue))

        // Footer row: W/L + Streak + Last Roll Pill + Bet/Stop Button
        val footerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        val wlTv = TextView(this).apply {
            text = "W:0 L:0"
            setTextColor(Color.parseColor("#B1BAD3"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        wlStreakText = wlTv

        val rollPill = TextView(this).apply {
            text = "--"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            setPadding(dp(7), dp(2), dp(7), dp(2))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#2F4553"))
            }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginEnd = dp(6)
            layoutParams = lp
        }
        lastRollPill = rollPill

        val actBtn = TextView(this).apply {
            text = "Bet"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1475E1"))
            }
            setOnClickListener {
                FloatingHudOverlayBridge.emitAction(HudOverlayAction.QuickBetOrStop)
            }
        }
        actionButton = actBtn

        footerRow.addView(wlTv)
        footerRow.addView(rollPill)
        footerRow.addView(actBtn)
        card.addView(footerRow)

        container.addView(bubbleFrame)
        container.addView(card)

        // Attach drag listener to both floating icon bubble (tap expands, drag moves) and expanded card
        attachDragHandler(bubbleFrame, onTap = {
            isMinimized = false
            applyMinimizedVisibility()
        })
        attachDragHandler(card, onTap = null)

        rootView = container
        clampPositionToScreen(params)
        applyMinimizedVisibility()
        bindSnapshot(FloatingHudOverlayBridge.snapshot.value)

        try {
            wm.addView(container, params)
            FloatingHudOverlayBridge.setOverlayRunning(true)
        } catch (_: Exception) {
            rootView = null
            FloatingHudOverlayBridge.setOverlayRunning(false)
            stopServiceCleanly()
        }
    }

    private fun attachDragHandler(target: View, onTap: (() -> Unit)?) {
        var initX = 0
        var initY = 0
        var initTouchX = 0f
        var initTouchY = 0f
        var moved = false

        target.setOnTouchListener { _, event ->
            val lp = layoutParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = lp.x
                    initY = lp.y
                    initTouchX = event.rawX
                    initTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initTouchX).toInt()
                    val dy = (event.rawY - initTouchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    lp.x = initX + dx
                    lp.y = initY + dy
                    clampPositionToScreen(lp)
                    try {
                        rootView?.let { windowManager?.updateViewLayout(it, lp) }
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        savePosition(lp.x, lp.y)
                    } else {
                        onTap?.invoke()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun clampPositionToScreen(lp: WindowManager.LayoutParams) {
        val dm = resources.displayMetrics
        val viewW = if (isMinimized) dp(58) else dp(228)
        val viewH = if (isMinimized) dp(58) else dp(136)
        val maxX = (dm.widthPixels - viewW).coerceAtLeast(0)
        val maxY = (dm.heightPixels - viewH).coerceAtLeast(dp(24))
        lp.x = lp.x.coerceIn(0, maxX)
        lp.y = lp.y.coerceIn(dp(24), maxY)
    }

    private fun savePosition(x: Int, y: Int) {
        try {
            getSharedPreferences(PREFS_OVERLAY_POS, MODE_PRIVATE)
                .edit()
                .putInt(KEY_POS_X, x)
                .putInt(KEY_POS_Y, y)
                .apply()
        } catch (_: Exception) {
        }
    }

    private fun applyMinimizedVisibility() {
        bubbleContainer?.visibility = if (isMinimized) View.VISIBLE else View.GONE
        expandedPanel?.visibility = if (isMinimized) View.GONE else View.VISIBLE
        val lp = layoutParams
        val root = rootView
        if (lp != null && root != null && root.isAttachedToWindow) {
            clampPositionToScreen(lp)
            try {
                windowManager?.updateViewLayout(root, lp)
            } catch (_: Exception) {
            }
        }
    }

    private fun bindSnapshot(snap: HudOverlaySnapshot) {
        if (lastAppliedStartMinimized != snap.startMinimized) {
            lastAppliedStartMinimized = snap.startMinimized
            isMinimized = snap.startMinimized
            applyMinimizedVisibility()
        }

        rootView?.alpha = snap.opacity.coerceIn(0.45f, 1.0f)

        val ringColor = when {
            snap.anyRunning -> Color.parseColor("#00E701")
            snap.isPlayBlocked -> Color.parseColor("#F59E0B")
            else -> Color.parseColor("#1475E1")
        }
        bubbleRingBackground?.setStroke(dp(2.5f), ringColor)
        bubbleBadgeBg?.setColor(
            when {
                snap.anyRunning -> Color.parseColor("#00C853")
                snap.isPlayBlocked -> Color.parseColor("#D97706")
                else -> Color.parseColor("#1475E1")
            },
        )
        bubbleBadgeText?.text = when {
            snap.anyRunning -> "RUN"
            snap.isPlayBlocked -> "LOCK"
            snap.lastRollText != "--" -> snap.lastRollText
            else -> "HUD"
        }

        titleText?.text = if (snap.anyRunning) "DiceBot • LIVE" else "DiceBot HUD"
        balanceValueText?.text = "${Formatters.crypto8(snap.balance)} ${snap.coinSymbol}"
        profitValueText?.text = Formatters.cryptoSigned8(snap.profit)
        wlStreakText?.text = "W:${snap.wins} L:${snap.losses} (${snap.streakText})"
        lastRollPill?.text = snap.lastRollText
        (lastRollPill?.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (snap.lastRollWin) "#00E701" else "#2F4553"),
        )
        lastRollPill?.setTextColor(if (snap.lastRollWin) Color.parseColor("#042009") else Color.WHITE)

        actionButton?.text = when {
            snap.anyRunning -> "Stop"
            snap.isPlayBlocked -> "Lock"
            else -> "Bet"
        }
        (actionButton?.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (snap.anyRunning) "#F59E0B" else "#1475E1"),
        )
    }

    private fun makeHeaderIconButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(3), dp(7), dp(3))
            setOnClickListener { onClick() }
        }
    }

    private fun makeStatRow(label: String, valueView: TextView): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, 0)
            val labelTv = TextView(this@FloatingHudOverlayService).apply {
                text = label
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            addView(labelTv)
            addView(valueView)
        }
    }

    private fun makeStatValueView(colorInt: Int): TextView {
        return TextView(this).apply {
            setTextColor(colorInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    private fun dp(value: Int): Int = dp(value.toFloat())

    private fun dp(value: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics,
        ).toInt()
    }

    private fun stopServiceCleanly() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    override fun onDestroy() {
        FloatingHudOverlayBridge.setOverlayRunning(false)
        serviceScope.cancel()
        try {
            rootView?.let { windowManager?.removeView(it) }
        } catch (_: Exception) {
        }
        rootView = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "dicebot_floating_hud_channel"
        private const val NOTIFICATION_ID = 4202
        private const val PREFS_OVERLAY_POS = "dicebot_overlay_pos"
        private const val KEY_POS_X = "pos_x"
        private const val KEY_POS_Y = "pos_y"
        private const val ACTION_START_HUD = "com.example.action.START_FLOATING_HUD"
        private const val ACTION_STOP_HUD = "com.example.action.STOP_FLOATING_HUD"
        private const val ACTION_CLOSE_FROM_NOTIFICATION = "com.example.action.CLOSE_HUD_FROM_NOTIF"

        fun canDrawOverlays(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        }

        fun clearSavedPosition(context: Context) {
            try {
                context.getSharedPreferences(PREFS_OVERLAY_POS, MODE_PRIVATE)
                    .edit()
                    .clear()
                    .apply()
            } catch (_: Exception) {
            }
        }

        fun start(context: Context) {
            if (!canDrawOverlays(context)) return
            val intent = Intent(context, FloatingHudOverlayService::class.java).apply {
                action = ACTION_START_HUD
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                try {
                    context.startService(intent)
                } catch (_: Exception) {
                }
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, FloatingHudOverlayService::class.java).apply {
                    action = ACTION_STOP_HUD
                }
                context.stopService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
