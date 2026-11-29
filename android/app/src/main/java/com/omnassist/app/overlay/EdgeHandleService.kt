package com.omnassist.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.omnassist.app.OmniAccessibilityService
import com.omnassist.app.OmniAssistApp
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
    private var panelSubtitle: TextView? = null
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
        store = (application as? OmniAssistApp)?.settings ?: SettingsStore(applicationContext)
        api = AssistApi()
        runCatching { startAsForeground() }
            .onFailure { Log.e(TAG, "startForeground failed", it) }

        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        attachHandle()
    }

    private fun attachHandle() {
        val view = View(this).apply {
            setBackgroundColor(0xFF2F6FED.toInt())
            contentDescription = "OmniAssist Edge Handle"
            alpha = 0.9f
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
            if (initialText.isNotBlank()) panelInput?.setText(initialText)
            refreshKeyStatus()
            panelInput?.requestFocus()
            return
        }

        val themed = ContextThemeWrapper(this, R.style.Theme_OmniAssist)
        val root = LayoutInflater.from(themed).inflate(R.layout.overlay_panel, null)
        val card = root.findViewById<View>(R.id.overlay_card)
        val input = root.findViewById<EditText>(R.id.overlay_input)
        val result = root.findViewById<TextView>(R.id.overlay_result)
        val subtitle = root.findViewById<TextView>(R.id.overlay_subtitle)
        val progress = root.findViewById<ProgressBar>(R.id.overlay_progress)
        val btnTranslate = root.findViewById<Button>(R.id.btn_translate)
        val btnExplain = root.findViewById<Button>(R.id.btn_explain)
        val btnReply = root.findViewById<Button>(R.id.btn_reply)
        val btnCopy = root.findViewById<Button>(R.id.btn_copy)
        val btnReplace = root.findViewById<Button>(R.id.btn_replace)
        val btnClose = root.findViewById<Button>(R.id.btn_close)

        root.setOnClickListener { dismissPanel() }
        card.setOnClickListener { /* block dismiss */ }

        if (initialText.isNotBlank()) {
            input.setText(initialText)
            input.setSelection(initialText.length)
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        runCatching { wm.addView(root, lp) }
            .onFailure {
                Log.e(TAG, "showPanel addView failed", it)
                return
            }

        panelRoot = root
        panelInput = input
        panelResult = result
        panelSubtitle = subtitle
        panelProgress = progress
        refreshKeyStatus()

        if (input.text.isNullOrBlank()) {
            root.postDelayed({
                if (panelRoot == null) return@postDelayed
                val clip = clipboardText(this)
                if (clip.isNotBlank() && input.text.isNullOrBlank()) {
                    input.setText(clip)
                    input.setSelection(clip.length)
                }
            }, 150)
        }

        btnTranslate.setOnClickListener {
            runAssist(input.text.toString(), AssistAction.TRANSLATE, null)
        }
        btnExplain.setOnClickListener {
            runAssist(input.text.toString(), AssistAction.EXPLAIN, null)
        }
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

    private fun refreshKeyStatus() {
        val settings = store.read()
        val count = settings.apiKeys.size
        panelSubtitle?.text = if (count == 0) {
            getString(R.string.keys_missing)
        } else {
            getString(R.string.keys_ready, count)
        }
        if (count == 0) {
            panelResult?.text = getString(R.string.err_no_keys)
        }
    }

    private fun mapError(code: String): String = when (code) {
        "NO_KEYS" -> getString(R.string.err_no_keys)
        "EMPTY" -> getString(R.string.err_empty)
        "FAILED" -> getString(R.string.err_failed)
        else -> code
    }

    private fun runReplyEnglish(text: String) {
        val t = text.trim()
        if (t.isBlank()) {
            panelResult?.text = getString(R.string.err_no_input)
            return
        }
        val base = store.read()
        if (base.apiKeys.isEmpty()) {
            panelResult?.text = getString(R.string.err_no_keys)
            refreshKeyStatus()
            return
        }
        val settings = base.copy(explainLang = "English", targetLang = "English")
        val question =
            "Write a natural English reply to this chat message. " +
                "Output ONLY the ready-to-send English reply (no quotes, no explanation). " +
                "Tone: ${settings.tone}."
        panelProgress?.visibility = View.VISIBLE
        panelResult?.text = ""
        scope.launch {
            when (val res = api.assist(settings, AssistAction.ASK, t, question)) {
                is AssistResult.Ok -> panelResult?.text = res.text
                is AssistResult.Err -> panelResult?.text = mapError(res.message)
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
        if (settings.apiKeys.isEmpty()) {
            panelResult?.text = getString(R.string.err_no_keys)
            refreshKeyStatus()
            return
        }
        panelProgress?.visibility = View.VISIBLE
        panelResult?.text = ""
        scope.launch {
            when (val res = api.assist(settings, action, t, question)) {
                is AssistResult.Ok -> panelResult?.text = res.text
                is AssistResult.Err -> panelResult?.text = mapError(res.message)
            }
            panelProgress?.visibility = View.GONE
        }
    }

    private fun dismissPanel() {
        panelRoot?.let { runCatching { wm.removeView(it) } }
        panelRoot = null
        panelInput = null
        panelResult = null
        panelSubtitle = null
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
        view.postDelayed({ view.alpha = 0.9f }, 120)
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
