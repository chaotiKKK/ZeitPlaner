package de.zeitplaner.app.reminders

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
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
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import de.zeitplaner.app.R

/**
 * Optional high-escalation overlay card for tasks or routines. Started only when the entry opted
 * into the overlay channel and the user granted "Display over other apps". Shows a foreground-service
 * notification while active.
 */
class ReminderOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var overlayView: FrameLayout? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoHide = Runnable { stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val targetRoutine = intent?.getStringExtra(EXTRA_TARGET) == TARGET_ROUTINE
        val taskId = intent?.getLongExtra(EXTRA_TASK_ID, -1L) ?: -1L
        val routineId = intent?.getLongExtra(EXTRA_ROUTINE_ID, -1L) ?: -1L
        val targetId = if (targetRoutine) routineId else taskId
        if (targetId <= 0 || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = NotificationCompat.Builder(this, ReminderDelivery.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(getString(R.string.overlay_service_title))
            .setContentText(getString(R.string.overlay_service_text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setSilent(true)
            .build()
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, SERVICE_NOTIFICATION_ID, notification, foregroundType)
        } catch (_: Throwable) {
            stopSelf()
            return START_NOT_STICKY
        }

        val taskName = intent?.getStringExtra(EXTRA_TASK_NAME).orEmpty().ifBlank { getString(R.string.app_name) }
        val level = intent?.getIntExtra(EXTRA_LEVEL, 0) ?: 0
        val maxLevel = intent?.getIntExtra(EXTRA_MAX_LEVEL, 3) ?: 3
        val snoozeMinutes = intent?.getIntExtra(EXTRA_SNOOZE_MINUTES, 5) ?: 5
        showOverlay(targetRoutine, targetId, taskName, level, maxLevel, snoozeMinutes)

        handler.removeCallbacks(autoHide)
        handler.postDelayed(autoHide, AUTO_HIDE_MILLIS)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoHide)
        overlayView?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: Throwable) {
                // already removed
            }
        }
        overlayView = null
        showingTaskId = null
        showingRoutineId = null
        super.onDestroy()
    }

    private fun showOverlay(
        targetRoutine: Boolean,
        targetId: Long,
        taskName: String,
        level: Int,
        maxLevel: Int,
        snoozeMinutes: Int,
    ) {
        overlayView?.let { old ->
            try {
                windowManager.removeView(old)
            } catch (_: Throwable) {
                // ignore
            }
        }
        if (targetRoutine) {
            showingRoutineId = targetId
            showingTaskId = null
        } else {
            showingTaskId = targetId
            showingRoutineId = null
        }

        val primary = ContextCompat.getColor(this, R.color.teal_primary)
        val dark = ContextCompat.getColor(this, R.color.text_primary)
        val pastel = ContextCompat.getColor(this, R.color.pastel_green)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(22).toFloat()
                setStroke(dp(2), primary)
            }
            elevation = dp(10).toFloat()
        }

        val header = TextView(this).apply {
            text = getString(R.string.overlay_stage, level, maxLevel)
            setTextColor(primary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val title = TextView(this).apply {
            text = taskName
            setTextColor(dark)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(4))
        }
        val hint = TextView(this).apply {
            text = getString(R.string.overlay_snooze_hint, snoozeMinutes)
            setTextColor(dark)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, 0, 0, dp(12))
        }
        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val doneButton = Button(this).apply {
            text = getString(R.string.notification_action_done)
            isAllCaps = false
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            background = GradientDrawable().apply {
                setColor(primary)
                cornerRadius = dp(14).toFloat()
            }
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener {
                sendAction(done = true, id = targetId, routine = targetRoutine)
                stopSelf()
            }
        }
        val snoozeButton = Button(this).apply {
            text = getString(R.string.notification_action_snooze, snoozeMinutes)
            isAllCaps = false
            setTextColor(dark)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            background = GradientDrawable().apply {
                setColor(pastel)
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), primary)
            }
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener {
                sendAction(done = false, id = targetId, routine = targetRoutine)
                stopSelf()
            }
        }
        val doneParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) }
        val snoozeParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) }
        buttonRow.addView(doneButton, doneParams)
        buttonRow.addView(snoozeButton, snoozeParams)

        card.addView(header)
        card.addView(title)
        card.addView(hint)
        card.addView(buttonRow)

        val wrapper = FrameLayout(this).apply {
            setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(card)
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(36)
        }
        try {
            windowManager.addView(wrapper, params)
            overlayView = wrapper
        } catch (_: Throwable) {
            stopSelf()
        }
    }

    private fun sendAction(done: Boolean, id: Long, routine: Boolean) {
        try {
            val intent = if (routine) {
                Intent(this, RoutineReminderReceiver::class.java)
                    .setAction(if (done) RoutineReminderReceiver.ACTION_DONE else RoutineReminderReceiver.ACTION_SNOOZE)
                    .putExtra(RoutineReminderReceiver.EXTRA_ROUTINE_ID, id)
            } else {
                Intent(this, ReminderReceiver::class.java)
                    .setAction(if (done) ReminderReceiver.ACTION_DONE else ReminderReceiver.ACTION_SNOOZE)
                    .putExtra(ReminderReceiver.EXTRA_TASK_ID, id)
            }
            sendBroadcast(intent)
        } catch (_: Throwable) {
            // ignore
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        const val EXTRA_TARGET = "overlay_target"
        const val TARGET_TASK = "task"
        const val TARGET_ROUTINE = "routine"
        const val EXTRA_TASK_ID = "overlay_task_id"
        const val EXTRA_ROUTINE_ID = "overlay_routine_id"
        const val EXTRA_TASK_NAME = "overlay_task_name"
        const val EXTRA_LEVEL = "overlay_level"
        const val EXTRA_MAX_LEVEL = "overlay_max_level"
        const val EXTRA_SNOOZE_MINUTES = "overlay_snooze_minutes"
        private const val SERVICE_NOTIFICATION_ID = 900_001
        private const val AUTO_HIDE_MILLIS = 60_000L

        @Volatile
        private var showingTaskId: Long? = null

        @Volatile
        private var showingRoutineId: Long? = null

        fun stopIfShowing(context: Context, taskId: Long) {
            if (showingTaskId == taskId) {
                try {
                    context.stopService(Intent(context, ReminderOverlayService::class.java))
                } catch (_: Throwable) {
                    // ignore
                }
            }
        }

        fun stopIfShowingRoutine(context: Context, routineId: Long) {
            if (showingRoutineId == routineId) {
                try {
                    context.stopService(Intent(context, ReminderOverlayService::class.java))
                } catch (_: Throwable) {
                    // ignore
                }
            }
        }
    }
}
