package com.omnassist.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.omnassist.app.OmniAccessibilityService.ScreenTextBox
import com.omnassist.app.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen overlay that highlights captured accessibility text boxes and lets
 * the user tap a single box or drag a selection rectangle across multiple boxes.
 */
class ScreenTextSelectorView(
    context: Context,
    private val boxes: List<ScreenTextBox>,
    private val onSelected: (String) -> Unit,
    private val onCancelled: () -> Unit,
) : FrameLayout(context) {

    private val canvasView = SelectorCanvasView(context)

    init {
        isFocusableInTouchMode = true
        requestFocus()

        addView(
            canvasView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )

        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val font = runCatching { ResourcesCompat.getFont(context, R.font.yekanbakh) }.getOrNull()

        val banner = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_overlay_card)
            elevation = 8f * density
            setPadding(dp(14), dp(8), dp(10), dp(8))
        }

        val hint = TextView(context).apply {
            text = context.getString(R.string.pick_screen_hint)
            setTextColor(0xFF142126.toInt())
            textSize = 13f
            typeface = font
        }
        banner.addView(
            hint,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )

        val btnCancel = Button(context, null, android.R.attr.borderlessButtonStyle).apply {
            text = context.getString(R.string.cancel)
            setTextColor(0xFF1D4ED8.toInt())
            textSize = 13f
            isAllCaps = false
            typeface = font
            setBackgroundResource(R.drawable.bg_overlay_chip)
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = dp(34)
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setOnClickListener { onCancelled() }
        }
        banner.addView(
            btnCancel,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(34),
            ).apply {
                marginStart = dp(10)
            },
        )

        val statusBarHeight = runCatching {
            val id = resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) resources.getDimensionPixelSize(id) else dp(28)
        }.getOrDefault(dp(28))

        addView(
            banner,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP).apply {
                topMargin = statusBarHeight + dp(10)
                marginStart = dp(14)
                marginEnd = dp(14)
            },
        )
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            onCancelled()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private inner class SelectorCanvasView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private val screenLoc = IntArray(2)
        private val tmpRectF = RectF()
        private val dragRect = RectF()

        private var downX = 0f
        private var downY = 0f
        private var dragging = false
        private var activeIndices: Set<Int> = emptySet()

        private val scrimPaint = Paint().apply {
            color = 0x38000000
            style = Paint.Style.FILL
        }
        private val boxFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x262F6FED
            style = Paint.Style.FILL
        }
        private val boxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xB82F6FED.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
        }
        private val activeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x552F6FED
            style = Paint.Style.FILL
        }
        private val activeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1D4ED8.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * density
        }
        private val lassoFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x221D4ED8
            style = Paint.Style.FILL
        }
        private val lassoStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1D4ED8.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
            pathEffect = DashPathEffect(floatArrayOf(8f * density, 5f * density), 0f)
        }

        private val cornerRadius = 8f * density

        override fun onDraw(canvas: Canvas) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
            getLocationOnScreen(screenLoc)
            val ox = screenLoc[0].toFloat()
            val oy = screenLoc[1].toFloat()

            boxes.forEachIndexed { index, box ->
                tmpRectF.set(
                    box.rect.left - ox,
                    box.rect.top - oy,
                    box.rect.right - ox,
                    box.rect.bottom - oy,
                )
                val active = index in activeIndices
                canvas.drawRoundRect(
                    tmpRectF,
                    cornerRadius,
                    cornerRadius,
                    if (active) activeFillPaint else boxFillPaint,
                )
                canvas.drawRoundRect(
                    tmpRectF,
                    cornerRadius,
                    cornerRadius,
                    if (active) activeStrokePaint else boxStrokePaint,
                )
            }

            if (dragging) {
                canvas.drawRoundRect(dragRect, cornerRadius, cornerRadius, lassoFillPaint)
                canvas.drawRoundRect(dragRect, cornerRadius, cornerRadius, lassoStrokePaint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    dragging = false
                    updateActiveForTap(event.x, event.y)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - downX
                    val dy = event.y - downY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        dragRect.set(
                            min(downX, event.x),
                            min(downY, event.y),
                            max(downX, event.x),
                            max(downY, event.y),
                        )
                        updateActiveForDrag()
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val chosen = if (dragging) {
                        collectActiveTexts()
                    } else {
                        findBestTapBox(event.x, event.y)?.text.orEmpty()
                    }
                    dragging = false
                    activeIndices = emptySet()
                    invalidate()
                    if (chosen.isNotBlank()) {
                        onSelected(chosen)
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    activeIndices = emptySet()
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private fun updateActiveForTap(vx: Float, vy: Float) {
            val idx = findBestTapIndex(vx, vy)
            activeIndices = if (idx >= 0) setOf(idx) else emptySet()
        }

        private fun updateActiveForDrag() {
            getLocationOnScreen(screenLoc)
            val screenDrag = Rect(
                (dragRect.left + screenLoc[0]).toInt(),
                (dragRect.top + screenLoc[1]).toInt(),
                (dragRect.right + screenLoc[0]).toInt(),
                (dragRect.bottom + screenLoc[1]).toInt(),
            )
            val hits = mutableSetOf<Int>()
            boxes.forEachIndexed { index, box ->
                if (Rect.intersects(screenDrag, box.rect)) {
                    hits.add(index)
                }
            }
            activeIndices = hits
        }

        private fun findBestTapIndex(vx: Float, vy: Float): Int {
            getLocationOnScreen(screenLoc)
            val sx = (vx + screenLoc[0]).toInt()
            val sy = (vy + screenLoc[1]).toInt()
            val pad = (8f * density).toInt()
            var bestIdx = -1
            var bestArea = Long.MAX_VALUE
            boxes.forEachIndexed { index, box ->
                val hit = sx >= box.rect.left - pad && sx <= box.rect.right + pad &&
                    sy >= box.rect.top - pad && sy <= box.rect.bottom + pad
                if (hit) {
                    val area = box.rect.width().toLong() * box.rect.height().toLong()
                    if (area < bestArea) {
                        bestArea = area
                        bestIdx = index
                    }
                }
            }
            return bestIdx
        }

        private fun findBestTapBox(vx: Float, vy: Float): ScreenTextBox? {
            val idx = findBestTapIndex(vx, vy)
            return if (idx >= 0) boxes[idx] else null
        }

        private fun collectActiveTexts(): String {
            if (activeIndices.isEmpty()) return ""
            return activeIndices.sorted()
                .map { boxes[it].text }
                .distinct()
                .joinToString("\n")
        }
    }
}
