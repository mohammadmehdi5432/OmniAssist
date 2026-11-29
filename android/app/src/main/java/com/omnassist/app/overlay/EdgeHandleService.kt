package com.omnassist.app.overlay

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.omnassist.app.EdgeAssistActivity
import com.omnassist.app.OmniAccessibilityService
import com.omnassist.app.R

class EdgeHandleService : Service() {

    private lateinit var wm: WindowManager
    private var handle: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        runCatching { startAsForeground() }
            .onFailure { Log.e(TAG, "startForeground failed", it) }

        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = View(this).apply {
            setBackgroundColor(0xFF1E63FF.toInt())
            contentDescription = "OmniAssist Edge Handle"
            alpha = 0.85f
        }

        val p = WindowManager.LayoutParams(
            dp(12),
            dp(72),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = 0
            y = 0
        }

        var downY = 0f
        var startY = 0
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.rawY
                    startY = p.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (event.rawY - downY).toInt()
                    if (kotlin.math.abs(dy) > 8) moved = true
                    p.y = startY + dy
                    runCatching { wm.updateViewLayout(view, p) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        pulse(view)
                        runCatching { launchAssistFromTrigger() }
                            .onFailure { Log.e(TAG, "edge tap launch failed", it) }
                    }
                    true
                }
                else -> false
            }
        }

        runCatching { wm.addView(view, p) }
            .onSuccess {
                handle = view
                running = true
            }
            .onFailure {
                Log.e(TAG, "addView failed", it)
                running = false
                // keep sticky service; user can toggle from UI
            }
    }

    override fun onDestroy() {
        handle?.let { v -> runCatching { wm.removeView(v) } }
        handle = null
        running = false
        super.onDestroy()
    }

    private fun launchAssistFromTrigger() {
        val inputText = OmniAccessibilityService.captureEditableTextOrSelection()
        val i = Intent(this, EdgeAssistActivity::class.java).apply {
            putExtra(EdgeAssistActivity.EXTRA_TEXT, inputText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        // Never silently fail: first try normal start, then PendingIntent fallback.
        val started = runCatching {
            startActivity(i)
            true
        }.getOrElse {
            Log.w(TAG, "startActivity failed, trying PendingIntent", it)
            false
        }

        if (!started) {
            runCatching {
                val pi = PendingIntent.getActivity(
                    this,
                    303,
                    i,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                if (Build.VERSION.SDK_INT >= 34) {
                    val opts = ActivityOptions.makeBasic().apply {
                        setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                        )
                    }
                    pi.send(this, 0, null, null, null, null, opts.toBundle())
                } else {
                    pi.send()
                }
            }.onFailure {
                Log.e(TAG, "PendingIntent launch failed", it)
            }
        }
    }

    private fun pulse(view: View) {
        runCatching {
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) {
                vib.vibrate(VibrationEffect.createOneShot(16, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION") vib.vibrate(16)
            }
        }.onFailure { Log.w(TAG, "haptic failed", it) }

        view.alpha = 1f
        view.postDelayed({ view.alpha = 0.85f }, 120)
    }

    private fun startAsForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.edge_channel_name),
                NotificationManager.IMPORTANCE_MIN,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                description = getString(R.string.edge_channel_desc)
            }
            nm.createNotificationChannel(ch)
        }

        val n: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle(getString(R.string.edge_notification_title))
            .setContentText(getString(R.string.edge_notification_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, n, ServiceInfoCompat.SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG = "EdgeHandleService"
        private const val CHANNEL_ID = "omnassist_edge"
        private const val NOTIFICATION_ID = 7741

        @Volatile private var running = false
        fun isRunning(): Boolean = running

        fun start(context: Context) {
            val i = Intent(context, EdgeHandleService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
            else context.startService(i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, EdgeHandleService::class.java))
        }
    }
}

private object ServiceInfoCompat {
    const val SPECIAL_USE = 1 shl 30
}
