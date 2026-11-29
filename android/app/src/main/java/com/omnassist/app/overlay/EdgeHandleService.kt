package com.omnassist.app.overlay

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import com.omnassist.app.EdgeAssistActivity
import com.omnassist.app.OmniAccessibilityService
import com.omnassist.app.R

class EdgeHandleService : Service() {

    private lateinit var wm: WindowManager
    private var handle: View? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = View(this).apply {
            setBackgroundColor(0x664A90E2)
            contentDescription = "OmniAssist Edge Handle"
            alpha = 0.9f
        }

        val p = WindowManager.LayoutParams(
            dp(10),
            dp(68),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = 0
            y = 0
        }

        var downX = 0f
        var downY = 0f
        var startY = 0
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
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
                        launchAssistFromTrigger()
                    }
                    true
                }

                else -> false
            }
        }

        wm.addView(view, p)
        handle = view
        params = p
    }

    override fun onDestroy() {
        handle?.let { v -> runCatching { wm.removeView(v) } }
        handle = null
        params = null
        super.onDestroy()
    }

    private fun launchAssistFromTrigger() {
        val inputText = OmniAccessibilityService.captureEditableTextOrSelection()
        val text = if (inputText.isNotBlank()) inputText else EdgeAssistActivity.clipboardText(this)
        if (text.isBlank()) {
            Toast.makeText(this, getString(R.string.a11y_no_selection), Toast.LENGTH_SHORT).show()
            return
        }
        EdgeAssistActivity.start(this, text)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        fun start(context: Context) {
            context.startService(Intent(context, EdgeHandleService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, EdgeHandleService::class.java))
        }
    }
}
