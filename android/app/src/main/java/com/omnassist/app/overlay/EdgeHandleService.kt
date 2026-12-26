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
import android.view.ViewGroup
import android.view.WindowManager
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.omnassist.app.OmniAccessibilityService
import com.omnassist.app.OmniAssistApp
import com.omnassist.app.R
import com.omnassist.app.data.AssistSettings
import com.omnassist.app.data.REPLY_LANG_OPTIONS
import com.omnassist.app.data.SettingsStore
import com.omnassist.app.data.languageLabelRes
import com.omnassist.app.data.shortLangLabel
import com.omnassist.app.network.AssistAction
import com.omnassist.app.network.AssistApi
import com.omnassist.app.network.AssistResult
import com.omnassist.app.util.ChatPlaceholders
import com.omnassist.app.util.LanguageHeuristics
import com.omnassist.app.util.MarkdownLite
import com.omnassist.app.util.OfflineTranslator
import com.omnassist.app.util.TtsHelper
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
    private var panelCard: LinearLayout? = null
    private var panelInput: EditText? = null
    private var panelResult: TextView? = null
    private var panelResultScroll: ScrollView? = null
    private var panelResultBar: View? = null
    private var panelResultBadge: TextView? = null
    private var btnSpeakResult: ImageButton? = null
    private var btnOfflineToggle: Button? = null
    private var panelProgress: ProgressBar? = null
    private var btnExpand: ImageButton? = null
    private var btnReply: Button? = null
    private var btnReplyLang: ImageButton? = null
    private var genderRow: View? = null
    private var btnGenderM: Button? = null
    private var btnGenderF: Button? = null
    private var selectorView: ScreenTextSelectorView? = null
    private var tts: TtsHelper? = null
    private var lastResultTargetLang: String = "English"
    private var autoTranslateStarted = false
    private var panelExpanded = false
    /** null | masculine | feminine */
    private var selectedGender: String? = null
    /** Whether the current panel translate should treat text as an outgoing draft. */
    private var panelOutgoingMode = false
    private var panelExplicitTargetLang: String? = null
    private var pendingSourceTextForContext: String? = null
    private var requestSeq = 0L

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
        dismissSelector()
        val cleaned = ChatPlaceholders.realTextOrEmpty(initialText)
        if (panelRoot != null) {
            if (cleaned.isNotBlank()) {
                setPanelExpanded(false)
                panelInput?.setText(cleaned)
                panelInput?.setSelection(cleaned.length)
                autoTranslateStarted = false
                selectedGender = LanguageHeuristics.inferGender(cleaned)
                refreshGenderButtons()
                genderRow?.visibility = View.VISIBLE
                maybeAutoTranslate()
            }
            panelInput?.requestFocus()
            return
        }

        autoTranslateStarted = false
        panelExpanded = false
        val themed = ContextThemeWrapper(this, R.style.Theme_OmniAssist)
        val root = LayoutInflater.from(themed).inflate(R.layout.overlay_panel, null)
        val card = root.findViewById<LinearLayout>(R.id.overlay_card)
        val input = root.findViewById<EditText>(R.id.overlay_input)
        val result = root.findViewById<TextView>(R.id.overlay_result)
        val resultScroll = root.findViewById<ScrollView>(R.id.overlay_result_scroll)
        val resultBar = root.findViewById<View>(R.id.overlay_result_bar)
        val resultBadge = root.findViewById<TextView>(R.id.overlay_result_badge)
        val speakBtn = root.findViewById<ImageButton>(R.id.btn_speak_result)
        val offlineToggleBtn = root.findViewById<Button>(R.id.btn_offline_toggle)
        val progress = root.findViewById<ProgressBar>(R.id.overlay_progress)
        val btnTranslate = root.findViewById<Button>(R.id.btn_translate)
        val btnExplain = root.findViewById<Button>(R.id.btn_explain)
        val btnReply = root.findViewById<Button>(R.id.btn_reply)
        val btnReplyLang = root.findViewById<ImageButton>(R.id.btn_reply_lang)
        val btnCopy = root.findViewById<Button>(R.id.btn_copy)
        val btnReplace = root.findViewById<Button>(R.id.btn_replace)
        val btnClose = root.findViewById<ImageButton>(R.id.btn_close)
        val btnPickScreen = root.findViewById<Button>(R.id.btn_pick_screen)
        val expandBtn = root.findViewById<ImageButton>(R.id.btn_expand)
        val btnClearInput = root.findViewById<ImageButton>(R.id.btn_clear_input)
        val btnCopyInput = root.findViewById<ImageButton>(R.id.btn_copy_input)
        val btnPasteInput = root.findViewById<ImageButton>(R.id.btn_paste_input)
        val genderRowView = root.findViewById<View>(R.id.overlay_gender_row)
        val genderM = root.findViewById<Button>(R.id.btn_gender_m)
        val genderF = root.findViewById<Button>(R.id.btn_gender_f)

        root.setOnClickListener { dismissPanel() }
        card.setOnClickListener { /* block dismiss */ }

        selectedGender = null
        panelOutgoingMode = false
        panelExplicitTargetLang = null
        fun syncClearVisibility() {
            val empty = input.text.isNullOrEmpty()
            btnClearInput.visibility = if (empty) View.GONE else View.VISIBLE
            btnCopyInput.visibility = if (empty) View.GONE else View.VISIBLE
            btnPasteInput.visibility = if (empty) View.VISIBLE else View.GONE
        }
        fun syncGenderRow(preferInfer: Boolean = false) {
            val text = input.text?.toString().orEmpty()
            val show = text.isNotBlank()
            genderRowView.visibility = if (show) View.VISIBLE else View.GONE
            if (!show) {
                selectedGender = null
            } else if (preferInfer || selectedGender == null) {
                LanguageHeuristics.inferGender(text)?.let { selectedGender = it }
            }
            refreshGenderButtons()
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                syncClearVisibility()
                // Keep a manual override while text remains; re-infer only if unset.
                syncGenderRow(preferInfer = false)
            }
        })
        btnCopyInput.setOnClickListener {
            val txt = input.text?.toString().orEmpty()
            if (txt.isNotBlank()) {
                copyText(txt)
                Toast.makeText(this, getString(R.string.copied), Toast.LENGTH_SHORT).show()
            }
        }
        btnPasteInput.setOnClickListener {
            val clip = clipboardText(this)
            if (clip.isNotBlank()) {
                input.setText(clip)
                input.setSelection(clip.length)
                syncGenderRow(preferInfer = true)
            }
        }
        btnClearInput.setOnClickListener {
            tts?.stop()
            input.setText("")
            panelResult?.text = ""
            panelResultBar?.visibility = View.GONE
            panelResultBadge?.visibility = View.GONE
            autoTranslateStarted = false
            selectedGender = null
            panelOutgoingMode = false
            panelExplicitTargetLang = null
            syncGenderRow()
            input.requestFocus()
        }
        fun retranslateForGender() {
            val t = input.text?.toString().orEmpty()
            if (t.isBlank()) return
            val explicit = panelExplicitTargetLang
            if (explicit != null) {
                runReplyTranslate(t, explicit)
            } else {
                runTranslate(t, outgoing = panelOutgoingMode)
            }
        }
        genderM.setOnClickListener {
            selectedGender = if (selectedGender == "masculine") null else "masculine"
            refreshGenderButtons()
            retranslateForGender()
        }
        genderF.setOnClickListener {
            selectedGender = if (selectedGender == "feminine") null else "feminine"
            refreshGenderButtons()
            retranslateForGender()
        }

        if (cleaned.isNotBlank()) {
            input.setText(cleaned)
            input.setSelection(cleaned.length)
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
        panelCard = card
        panelInput = input
        panelResult = result
        panelResultScroll = resultScroll
        panelResultBar = resultBar
        panelResultBadge = resultBadge
        btnSpeakResult = speakBtn
        btnOfflineToggle = offlineToggleBtn
        panelProgress = progress
        btnExpand = expandBtn
        this.btnReply = btnReply
        this.btnReplyLang = btnReplyLang
        genderRow = genderRowView
        btnGenderM = genderM
        btnGenderF = genderF

        if (tts == null) {
            tts = TtsHelper(this) { speaking ->
                btnSpeakResult?.setImageResource(
                    if (speaking) R.drawable.ic_stop else R.drawable.ic_volume_up,
                )
                btnSpeakResult?.contentDescription = getString(
                    if (speaking) R.string.stop_speak else R.string.speak,
                )
            }
        }
        speakBtn.setOnClickListener {
            val out = panelResult?.text?.toString().orEmpty()
            if (out.isNotBlank()) {
                tts?.toggle(out, lastResultTargetLang)
            }
        }
        refreshOfflineChip()
        offlineToggleBtn.setOnClickListener {
            val next = !store.read().offlineMode
            store.setOfflineMode(next)
            refreshOfflineChip()
            val cur = input.text?.toString().orEmpty()
            if (cur.isNotBlank()) {
                val explicit = panelExplicitTargetLang
                if (explicit != null) {
                    runReplyTranslate(cur, explicit)
                } else {
                    runTranslate(cur, outgoing = panelOutgoingMode)
                }
            }
        }

        syncClearVisibility()
        syncGenderRow(preferInfer = true)

        expandBtn.setOnClickListener { setPanelExpanded(!panelExpanded) }
        refreshReplyButtonLabel()

        if (input.text.isNullOrBlank()) {
            root.postDelayed({
                if (panelRoot == null) return@postDelayed
                val clip = ChatPlaceholders.realTextOrEmpty(clipboardText(this))
                if (clip.isNotBlank() && input.text.isNullOrBlank()) {
                    input.setText(clip)
                    input.setSelection(clip.length)
                    syncGenderRow(preferInfer = true)
                }
                maybeAutoTranslate()
            }, 120)
        } else {
            maybeAutoTranslate()
        }

        btnPickScreen.setOnClickListener { startScreenTextSelection() }

        btnTranslate.setOnClickListener {
            runTranslate(input.text.toString(), outgoing = true)
        }
        btnExplain.setOnClickListener {
            runAssist(
                input.text.toString(),
                AssistAction.EXPLAIN,
                renderMarkdown = true,
                afterOk = { setPanelExpanded(true) },
            )
        }
        btnReply.setOnClickListener {
            // Main button stays a one-tap translate to the saved reply language.
            runReplyTranslate(input.text.toString(), store.read().replyTargetLang)
        }
        btnReplyLang.setOnClickListener { v ->
            // Tiny caret only: change default reply language (then translate once).
            showReplyLangMenu(v) { lang ->
                runReplyTranslate(input.text.toString(), lang)
            }
        }
        btnCopy.setOnClickListener {
            val out = result.text?.toString().orEmpty()
            if (out.isBlank()) return@setOnClickListener
            copyText(out)
            flashCopied(btnCopy)
        }
        btnReplace.setOnClickListener {
            val out = result.text?.toString().orEmpty()
            if (out.isBlank()) return@setOnClickListener
            copyText(out)
            dismissPanel()
            OmniAccessibilityService.replaceAfterDelay(this, out, 400L) { replaced ->
                if (replaced) {
                    Toast.makeText(this, getString(R.string.replaced_via_a11y), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, getString(R.string.copied_replace_fallback), Toast.LENGTH_LONG).show()
                }
            }
        }
        btnClose.setOnClickListener { dismissPanel() }
    }

    private fun refreshReplyButtonLabel() {
        val lang = store.read().replyTargetLang
        btnReply?.text = getString(R.string.reply_to, shortLangLabel(lang))
    }

    private fun refreshOfflineChip() {
        val btn = btnOfflineToggle ?: return
        val on = store.read().offlineMode
        btn.setBackgroundResource(
            if (on) R.drawable.bg_overlay_chip_selected else R.drawable.bg_overlay_chip,
        )
        btn.setTextColor(if (on) 0xFF1E3A8A.toInt() else 0xFF1D4ED8.toInt())
        btn.text = getString(if (on) R.string.offline_chip_on else R.string.offline_chip)
    }

    private fun runReplyTranslate(text: String, lang: String) {
        panelOutgoingMode = true
        panelExplicitTargetLang = lang
        runAssist(
            text,
            AssistAction.TRANSLATE,
            settingsOverride = { it.copy(sourceLang = "auto", targetLang = lang) },
            renderMarkdown = false,
            useContext = true,
            rememberAsIncoming = false,
        )
    }

    private fun refreshGenderButtons() {
        fun style(btn: Button?, selected: Boolean) {
            btn ?: return
            btn.setBackgroundResource(
                if (selected) R.drawable.bg_overlay_chip_selected
                else R.drawable.bg_overlay_chip,
            )
            btn.setTextColor(if (selected) 0xFF1E3A8A.toInt() else 0xFF1D4ED8.toInt())
            btn.alpha = if (selected || selectedGender == null) 1f else 0.7f
        }
        style(btnGenderM, selectedGender == "masculine")
        style(btnGenderF, selectedGender == "feminine")
    }

    private fun showReplyLangMenu(anchor: View, onPicked: (String) -> Unit) {
        val popup = PopupMenu(ContextThemeWrapper(this, R.style.Theme_OmniAssist), anchor)
        REPLY_LANG_OPTIONS.forEachIndexed { index, lang ->
            popup.menu.add(0, index, index, getString(languageLabelRes(lang)))
        }
        popup.setOnMenuItemClickListener { item ->
            val lang = REPLY_LANG_OPTIONS.getOrNull(item.itemId) ?: return@setOnMenuItemClickListener false
            store.setReplyTargetLang(lang)
            refreshReplyButtonLabel()
            onPicked(lang)
            true
        }
        popup.show()
    }

    private fun maybeAutoTranslate() {
        if (autoTranslateStarted) return
        val text = panelInput?.text?.toString()?.trim().orEmpty()
        if (text.isBlank()) return
        val settings = store.read()
        if (settings.apiKeys.isEmpty() && !settings.offlineMode && !settings.offlineFallback) {
            setResultPlain(getString(R.string.err_no_keys))
            return
        }
        val fp = LanguageHeuristics.fingerprint(text)
        if (fp.isNotEmpty() && fp == settings.lastAutoTranslateFingerprint) {
            // Already translated this clipboard/message — skip to save tokens.
            autoTranslateStarted = true
            panelOutgoingMode = false
            if (selectedGender == null) {
                selectedGender = LanguageHeuristics.inferGender(text)
                refreshGenderButtons()
            }
            if (settings.lastContextTranslation.isNotBlank() &&
                fp == LanguageHeuristics.fingerprint(settings.lastContextOriginal)
            ) {
                setResultPlain(settings.lastContextTranslation)
            }
            return
        }
        autoTranslateStarted = true
        runTranslate(text, outgoing = false)
    }

    private fun runTranslate(text: String, outgoing: Boolean) {
        panelOutgoingMode = outgoing
        panelExplicitTargetLang = null
        val base = store.read()
        val target = if (outgoing) {
            LanguageHeuristics.resolveTranslateTarget(
                text = text,
                readingTarget = base.targetLang,
                replyTarget = base.replyTargetLang,
            )
        } else {
            base.targetLang
        }
        // Prefer explicit chip; otherwise infer from he/she / 他/她 in this text.
        if (selectedGender == null) {
            selectedGender = LanguageHeuristics.inferGender(text)
            refreshGenderButtons()
        }
        if (text.isNotBlank()) {
            genderRow?.visibility = View.VISIBLE
        }
        runAssist(
            text,
            AssistAction.TRANSLATE,
            settingsOverride = {
                it.copy(
                    sourceLang = if (outgoing) "auto" else it.sourceLang,
                    targetLang = target,
                )
            },
            renderMarkdown = false,
            useContext = outgoing,
            rememberAsIncoming = !outgoing,
        )
    }

    private fun mapError(code: String): String = when (code) {
        "NO_KEYS" -> getString(R.string.err_no_keys)
        "EMPTY" -> getString(R.string.err_empty)
        "FAILED" -> getString(R.string.err_failed)
        "ERR_INVALID_KEY" -> getString(R.string.err_invalid_key)
        "ERR_QUOTA" -> getString(R.string.err_quota)
        "ERR_TIMEOUT" -> getString(R.string.err_timeout)
        "ERR_BLOCKED" -> getString(R.string.err_blocked)
        "ERR_SERVER" -> getString(R.string.err_server)
        "ERR_NETWORK" -> getString(R.string.err_network)
        "ERR_PROVIDER" -> getString(R.string.err_provider)
        "ERR_QUESTION_REQUIRED" -> getString(R.string.err_question_required)
        else -> if (code.startsWith("ERR_")) getString(R.string.err_provider) else code
    }

    private fun setResultPlain(text: String, isOffline: Boolean = false) {
        panelResult?.text = text
        panelResultBadge?.visibility = if (isOffline && text.isNotBlank()) View.VISIBLE else View.GONE
        panelResultBar?.visibility = if (text.isNotBlank()) View.VISIBLE else View.GONE
    }

    private fun setResultContent(
        text: String,
        markdown: Boolean,
        targetLang: String,
        isOffline: Boolean = false,
    ) {
        val tv = panelResult ?: return
        lastResultTargetLang = targetLang
        if (markdown) {
            tv.text = MarkdownLite.toSpanned(text)
        } else {
            tv.text = text
        }
        panelResultBadge?.visibility = if (isOffline && text.isNotBlank()) View.VISIBLE else View.GONE
        panelResultBar?.visibility = if (text.isNotBlank()) View.VISIBLE else View.GONE
        panelResultScroll?.post { panelResultScroll?.scrollTo(0, 0) }
    }

    private fun runAssist(
        text: String,
        action: AssistAction,
        settingsOverride: ((AssistSettings) -> AssistSettings)? = null,
        renderMarkdown: Boolean,
        afterOk: (() -> Unit)? = null,
        useContext: Boolean = false,
        rememberAsIncoming: Boolean = false,
    ) {
        val t = text.trim()
        if (t.isBlank()) {
            setResultPlain(getString(R.string.err_no_input))
            return
        }
        val base = store.read()
        val settings = settingsOverride?.invoke(base) ?: base
        val spokenLang = if (action == AssistAction.EXPLAIN) settings.explainLang else settings.targetLang
        val contextText = if (useContext && base.lastContextOriginal.isNotBlank()) {
            buildString {
                append("Incoming message:\n")
                append(base.lastContextOriginal.trim())
                if (base.lastContextTranslation.isNotBlank()) {
                    append("\nMeaning (already translated, not an output example):\n")
                    append(base.lastContextTranslation.trim())
                }
            }
        } else {
            null
        }
        val gender = selectedGender
        pendingSourceTextForContext = t
        val mySeq = ++requestSeq
        tts?.stop()
        panelProgress?.visibility = View.VISIBLE
        setResultPlain("")
        scope.launch {
            suspend fun tryOffline(allowDownload: Boolean): OfflineTranslator.Outcome =
                OfflineTranslator.translate(
                    text = t,
                    sourceLang = settings.sourceLang,
                    targetLang = settings.targetLang,
                    allowDownload = allowDownload,
                )

            if (action == AssistAction.TRANSLATE && base.offlineMode) {
                val off = tryOffline(allowDownload = true)
                if (mySeq != requestSeq || panelRoot == null) return@launch
                when (off) {
                    is OfflineTranslator.Outcome.Ok -> {
                        setResultContent(off.text, false, spokenLang, isOffline = true)
                        if (rememberAsIncoming) {
                            store.rememberTranslationContext(t, off.text)
                            store.rememberAutoTranslateFingerprint(LanguageHeuristics.fingerprint(t))
                        }
                    }
                    is OfflineTranslator.Outcome.Err -> {
                        val msg = when (off.reason) {
                            "UNSUPPORTED" -> getString(R.string.offline_unsupported)
                            "MODEL_MISSING" -> getString(R.string.offline_model_missing)
                            else -> getString(R.string.offline_download_failed)
                        }
                        setResultPlain(msg)
                    }
                }
                panelProgress?.visibility = View.GONE
                return@launch
            }

            if (base.apiKeys.isEmpty()) {
                if (action == AssistAction.TRANSLATE && base.offlineFallback) {
                    val off = tryOffline(allowDownload = false)
                    if (mySeq != requestSeq || panelRoot == null) return@launch
                    if (off is OfflineTranslator.Outcome.Ok) {
                        setResultContent(off.text, false, spokenLang, isOffline = true)
                        panelProgress?.visibility = View.GONE
                        return@launch
                    }
                }
                if (mySeq != requestSeq || panelRoot == null) return@launch
                setResultPlain(getString(R.string.err_no_keys))
                panelProgress?.visibility = View.GONE
                return@launch
            }

            val res = api.assist(
                settings = settings,
                action = action,
                text = t,
                question = null,
                context = contextText,
                gender = gender,
            )
            if (mySeq != requestSeq || panelRoot == null) return@launch
            when (res) {
                is AssistResult.Ok -> {
                    setResultContent(res.text, renderMarkdown, spokenLang, isOffline = false)
                    if (action == AssistAction.TRANSLATE) {
                        val src = pendingSourceTextForContext.orEmpty()
                        if (rememberAsIncoming) {
                            store.rememberTranslationContext(src, res.text)
                            store.rememberAutoTranslateFingerprint(
                                LanguageHeuristics.fingerprint(src),
                            )
                        } else if (useContext) {
                            // Outgoing reply — keep previous incoming context.
                        } else {
                            store.rememberTranslationContext(src, res.text)
                        }
                    }
                    afterOk?.invoke()
                }
                is AssistResult.Err -> {
                    val canFallback = action == AssistAction.TRANSLATE &&
                        base.offlineFallback &&
                        res.code in setOf("ERR_NETWORK", "ERR_TIMEOUT", "ERR_QUOTA", "ERR_SERVER")
                    if (canFallback) {
                        val off = tryOffline(allowDownload = false)
                        if (mySeq != requestSeq || panelRoot == null) return@launch
                        if (off is OfflineTranslator.Outcome.Ok) {
                            setResultContent(off.text, false, spokenLang, isOffline = true)
                            panelProgress?.visibility = View.GONE
                            return@launch
                        }
                    }
                    setResultPlain(mapError(res.code))
                }
            }
            panelProgress?.visibility = View.GONE
        }
    }

    private fun setPanelExpanded(expanded: Boolean) {
        val card = panelCard ?: return
        val scroll = panelResultScroll ?: return
        val input = panelInput
        panelExpanded = expanded

        val cardLp = (card.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            )
        if (expanded) {
            cardLp.height = ViewGroup.LayoutParams.MATCH_PARENT
            cardLp.gravity = Gravity.BOTTOM
            input?.visibility = View.GONE
            scroll.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
            btnExpand?.setImageResource(R.drawable.ic_collapse)
            btnExpand?.contentDescription = getString(R.string.collapse)
        } else {
            cardLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            cardLp.gravity = Gravity.BOTTOM
            input?.visibility = View.VISIBLE
            scroll.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(180),
            )
            btnExpand?.setImageResource(R.drawable.ic_expand)
            btnExpand?.contentDescription = getString(R.string.expand)
        }
        card.layoutParams = cardLp
        card.requestLayout()
    }

    private fun startScreenTextSelection() {
        if (!OmniAccessibilityService.isConnected()) {
            Toast.makeText(this, getString(R.string.pick_screen_need_a11y), Toast.LENGTH_LONG).show()
            return
        }
        dismissPanel()
        handle?.visibility = View.GONE
        val anchor = handle ?: return
        anchor.postDelayed({
            val boxes = OmniAccessibilityService.captureScreenTextBoxes()
            if (boxes.isEmpty()) {
                handle?.visibility = View.VISIBLE
                Toast.makeText(this, getString(R.string.pick_screen_empty), Toast.LENGTH_SHORT).show()
                showPanel("")
                return@postDelayed
            }
            val view = ScreenTextSelectorView(
                context = ContextThemeWrapper(this, R.style.Theme_OmniAssist),
                boxes = boxes,
                onSelected = { selected ->
                    dismissSelector()
                    showPanel(selected)
                },
                onCancelled = {
                    dismissSelector()
                    showPanel("")
                },
            )
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                if (Build.VERSION.SDK_INT >= 28) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            runCatching { wm.addView(view, lp) }
                .onSuccess { selectorView = view }
                .onFailure {
                    Log.e(TAG, "selector addView failed", it)
                    handle?.visibility = View.VISIBLE
                    showPanel("")
                }
        }, 150L)
    }

    private fun dismissSelector() {
        selectorView?.let { runCatching { wm.removeView(it) } }
        selectorView = null
        handle?.visibility = View.VISIBLE
    }

    private fun dismissPanel() {
        requestSeq++
        tts?.stop()
        panelRoot?.let { runCatching { wm.removeView(it) } }
        panelRoot = null
        panelCard = null
        panelInput = null
        panelResult = null
        panelResultScroll = null
        panelResultBar = null
        panelResultBadge = null
        btnSpeakResult = null
        btnOfflineToggle = null
        panelProgress = null
        btnExpand = null
        btnReply = null
        btnReplyLang = null
        genderRow = null
        btnGenderM = null
        btnGenderF = null
        autoTranslateStarted = false
        panelExpanded = false
        selectedGender = null
        panelOutgoingMode = false
        panelExplicitTargetLang = null
        pendingSourceTextForContext = null
    }

    override fun onDestroy() {
        dismissSelector()
        dismissPanel()
        tts?.release()
        tts = null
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

    private fun flashCopied(btn: Button) {
        btn.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_check, 0, 0, 0)
        btn.text = getString(R.string.copied)
        btn.isEnabled = false
        btn.postDelayed({
            if (panelRoot == null) return@postDelayed
            btn.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_copy, 0, 0, 0)
            btn.text = getString(R.string.copy)
            btn.isEnabled = true
        }, 1400)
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
