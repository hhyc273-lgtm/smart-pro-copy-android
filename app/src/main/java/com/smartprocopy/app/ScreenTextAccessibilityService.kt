package com.smartprocopy.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.text.InputType
import android.graphics.Typeface
import android.os.Build
import android.view.WindowManager.LayoutParams

/**
 * User-enabled accessibility overlay. It only reads text explicitly selected
 * by the user (selection-changed events), keeps it on-device, and never uploads it.
 */
class ScreenTextAccessibilityService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var panel: View? = null
    private var bubbleParams: LayoutParams? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        showBubble()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) return
        val node = event.source
        val selected = extractSelection(event, node)
        node?.recycle()
        if (selected.isNotBlank()) {
            getSharedPreferences("smart_pro_copy", MODE_PRIVATE)
                .edit().putString("selected_text", selected).apply()
        }
    }

    private fun extractSelection(event: AccessibilityEvent, node: AccessibilityNodeInfo?): String {
        val text = node?.text?.toString().orEmpty()
        val start = node?.textSelectionStart ?: -1
        val end = node?.textSelectionEnd ?: -1
        if (text.isNotEmpty() && start >= 0 && end > start && end <= text.length) {
            return text.substring(start, end).trim()
        }
        return event.text?.joinToString("")?.toString()?.trim().orEmpty()
    }

    private fun showBubble() {
        if (bubble != null) return
        val view = TextView(this).apply {
            text = "نسخ"
            textSize = 14f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = rounded(0xFF5145D8.toInt(), 100f)
            elevation = 12f
            setPadding(18, 12, 18, 12)
        }
        val p = LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = 12
            y = 0
        }
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        view.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = p.x; startY = p.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = (startX + downX - e.rawX).toInt().coerceAtLeast(0)
                    p.y = (startY + e.rawY - downY).toInt()
                    runCatching { wm.updateViewLayout(view, p) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (kotlin.math.abs(e.rawX - downX) < 10 && kotlin.math.abs(e.rawY - downY) < 10) {
                        showPanel()
                    }
                    true
                }
                else -> true
            }
        }
        bubble = view
        bubbleParams = p
        runCatching { wm.addView(view, p) }.onFailure { bubble = null }
    }

    private fun showPanel() {
        if (panel != null) {
            closePanel()
            return
        }
        val prefs = getSharedPreferences("smart_pro_copy", MODE_PRIVATE)
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val selected = prefs.getString("selected_text", "").orEmpty()
        val initial = selected.ifBlank {
            if (clipboard.hasPrimaryClip()) clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty() else ""
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 16, 18, 16)
            background = rounded(0xFF20212A.toInt(), 22f)
            elevation = 18f
        }
        val title = TextView(this).apply {
            text = "الناسخ الذكي"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val editor = EditText(this).apply {
            setText(initial)
            setTextColor(Color.WHITE)
            setHintTextColor(0xFFB8B8C4.toInt())
            setHint("حدد نصاً من الشاشة أو الصقه هنا")
            textSize = 15f
            minLines = 4
            maxLines = 8
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = rounded(0xFF353642.toInt(), 14f)
            setPadding(12, 10, 12, 10)
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
        buttons.addView(actionButton("تنظيف") {
            editor.setText(editor.text.toString()
                .replace(Regex("https?://\\S+"), "")
                .replace(Regex("[\\t\\n\\r ]+"), " ").trim())
        }, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(actionButton("نسخ") {
            val value = editor.text.toString().trim()
            if (value.isNotEmpty()) {
                clipboard.setPrimaryClip(ClipData.newPlainText("Smart Pro Copy", value))
                saveHistory(value)
                Toast.makeText(this, "تم نسخ النص", Toast.LENGTH_SHORT).show()
                closePanel()
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(actionButton("إغلاق") { closePanel() }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(title)
        root.addView(editor, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 12; bottomMargin = 8 })
        root.addView(buttons)
        val params = LayoutParams(
            (resources.displayMetrics.widthPixels * 0.88f).toInt(),
            LayoutParams.WRAP_CONTENT,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }
        panel = root
        runCatching { wm.addView(root, params) }.onFailure { panel = null }
    }

    private fun saveHistory(value: String) {
        val prefs = getSharedPreferences("smart_pro_copy", MODE_PRIVATE)
        val old = (0 until 10).mapNotNull { i -> prefs.getString("history_$i", null) }
        val all = (listOf(value) + old.filter { it != value }).take(10)
        prefs.edit().apply {
            (0 until 10).forEach { i -> remove("history_$i") }
            all.forEachIndexed { i, s -> putString("history_$i", s) }
        }.apply()
    }

    private fun closePanel() {
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
    }

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        closePanel()
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null
        super.onDestroy()
    }
}