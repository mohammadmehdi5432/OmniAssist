package com.omnassist.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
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
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.omnassist.app.OmniAccessibilityService
import com.omnassist.app.R
import com.omnassist.app.data.SettingsStore
import com.omnassist.app.network.AssistAction
import com.omnassist.app.network.AssistApi
import com.omnassist.app.network.AssistResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class EdgeHandleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var wm: WindowManager
    private lateinit var api: AssistApi
    private lateinit var store: SettingsStore

    private var handle: View? = null
    private var panelRoot: View? = null
    private var panelInput: EditText? = null
    private var panelResult: TextView? = null
    private var panelProgress: ProgressBar? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SHOW_PANEL) {
            val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
            showPanel(text)
        }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        store = SettingsStore(this)
        api = AssistApi()
        runCatching { startAsForeground() }
            .onFailure { Log.e(TAG, "startForeground failed", it) }

        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        attachHandle()
    }

    private fun attachHandle() {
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
                        val text = OmniAccessibilityService.captureEditableTextOrSelection()
                        showPanel(text)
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
                stopSelf()
            }
    }

    private fun showPanel(initialText: String) {
        if (panelRoot != null) {
            panelInput?.requestFocus()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0x8A000000.toInt())
            setOnClickListener { dismissPanel() }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            isClickable = true
            isFocusable = true
            setOnClickListener { }
        }

        val title = TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 18f
            setTextColor(Color.BLACK)
        }

        val input = EditText(this).apply {
            hint = getString(R.string.input_text_label)
            setText(initialText)
            minLines = 2
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val btnTranslate = Button(this).apply { text = getString(R.string.action_translate) }
        val btnExplain = Button(this).apply { text = getString(R.string.action_explain) }
        val btnReply = Button(this).apply { text = getString(R.string.reply_en) }

        actions.addView(btnTranslate, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(btnExplain, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(btnReply, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val progress = ProgressBar(this).apply { visibility = View.GONE }

        val result = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.BLACK)
            setPadding(0, dp(8), 0, dp(8))
        }

        val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnCopy = Button(this).apply { text = getString(R.string.copy) }
        val btnReplace = Button(this).apply { text = getString(R.string.replace) }
        val btnClose = Button(this).apply { text = getString(R.string.close) }

        footer.addView(btnCopy, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        footer.addView(btnReplace, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        footer.addView(btnClose, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        card.addView(title)
        card.addView(input)
        card.addView(actions)
        card.addView(progress)
        card.addView(result)
        card.addView(footer)

        val spacer = View(this)
        root.addView(spacer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
        }

        runCatching { wm.addView(root, lp) }
            .onFailure {
                Log.e(TAG, "showPanel addView failed", it)
                return
            }

        panelRoot = root
        panelInput = input
        panelResult = result
        panelProgress = progress

        if (input.text.isNullOrBlank()) {
            root.postDelayed({
                if (panelRoot == null) return@postDelayed
                val clip = clipboardText(this)
                if (clip.isNotBlank() && input.text.isNullOrBlank()) {
                    input.setText(clip)
                }
            }, 150)
        }

        btnTranslate.setOnClickListener { runAssist(input.text.toString(), AssistAction.TRANSLATE, null) }
        btnExplain.setOnClickListener { runAssist(input.text.toString(), AssistAction.EXPLAIN, null) }
        btnReply.setOnClickListener { runReplyEnglish(input.text.toString()) }
        btnCopy.setOnClickListener {
            val out = result.text?.toString().orEmpty()
            if (out.isBlank()) return@setOnClickListener
            copyText(out)
            Toast.makeText(this, getString(R.string.copied), Toast.LENGTH_SHORT).show()
        }
        btnReplace.setOnClickListener {
            val out = result.text?.toString().orEmpty()
            if (out.isBlank()) return@setOnClickListener
            val replaced = OmniAccessibilityService.replaceInFocusedInput(this, out)
            if (replaced) {
                Toast.makeText(this, getString(R.string.replaced_via_a11y), Toast.LENGTH_SHORT).show()
                dismissPanel()
            } else {
                copyText(out)
                Toast.makeText(this, getString(R.string.copied_replace_fallback), Toast.LENGTH_LONG).show()
            }
        }
        btnClose.setOnClickListener { dismissPanel() }
    }

    private fun runReplyEnglish(text: String) {
        val t = text.trim()
        if (t.isBlank()) {
            panelResult?.text = getString(R.string.err_no_input)
            return
        }
        val settings = store.read().copy(targetLang = "English", sourceLang = "Persian")
        panelProgress?.visibility = View.VISIBLE
        scope.launch {
            when (val res = api.assist(settings, AssistAction.TRANSLATE, t, null)) {
                is AssistResult.Ok -> panelResult?.text = res.text
                is AssistResult.Err -> panelResult?.text = res.message
            }
            panelProgress?.visibility = View.GONE
        }
    }

    private fun runAssist(text: String, action: AssistAction, question: String?) {
        val t = text.trim()
        if (t.isBlank()) {
            panelResult?.text = getString(R.string.err_no_input)
            return
        }
        val settings = store.read()
        panelProgress?.visibility = View.VISIBLE
        scope.launch {
            when (val res = api.assist(settings, action, t, question)) {
                is AssistResult.Ok -> panelResult?.text = res.text
                is AssistResult.Err -> panelResult?.text = res.message
            }
            panelProgress?.visibility = View.GONE
        }
    }

    private fun dismissPanel() {
        panelRoot?.let { runCatching { wm.removeView(it) } }
        panelRoot = null
        panelInput = null
        panelResult = null
        panelProgress = null
    }

    override fun onDestroy() {
        dismissPanel()
        handle?.let { v -> runCatching { wm.removeView(v) } }
        handle = null
        running = false
        scope.cancel()
        super.onDestroy()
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

    private fun copyText(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("OmniAssist", text))
    }

    private fun clipboardText(context: Context): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip ?: return ""
        if (clip.itemCount == 0) return ""
        return clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG = "EdgeHandleService"
        private const val CHANNEL_ID = "omnassist_edge"
        private const val NOTIFICATION_ID = 7741
        const val ACTION_SHOW_PANEL = "com.omnassist.app.action.SHOW_PANEL"
        const val EXTRA_TEXT = "extra_text"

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

        fun trigger(context: Context, text: String = "") {
            val i = Intent(context, EdgeHandleService::class.java).apply {
                action = ACTION_SHOW_PANEL
                putExtra(EXTRA_TEXT, text)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
            else context.startService(i)
        }
    }
}

private object ServiceInfoCompat {
    const val SPECIAL_USE = 1 shl 30
}
