package io.github.thameralgeria.ultrakeyboard.settings

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

internal class SettingsStyle(private val context: Context, mode: String) {
    val dark = when (mode) {
        KeyboardPreferences.DARK -> true
        KeyboardPreferences.LIGHT -> false
        else -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
    }

    val background = color(0xf0f4ef, 0x111916)
    val surface = color(0xfbfdf9, 0x1b2621)
    val text = color(0x182920, 0xf0f5ed)
    val muted = color(0x506457, 0xb5c6b9)
    val accent = color(0x126249, 0xa1e6c6)
    val accentSurface = color(0xd9efe2, 0x2b473b)
    val outline = color(0xd4e1d6, 0x3a5043)
    val field = color(0xf1f6f0, 0x141e19)
    val hero = color(0x16352a, 0x213c30)
    val heroText = 0xfff7fcf8.toInt()
    val heroMuted = 0xffbbd2c3.toInt()
    val mint = 0xffabebc8.toInt()
    val ink = 0xff17392a.toInt()
    val heroField = color(0x10291f, 0x172e23)

    fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    fun vertical(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.START
    }

    fun horizontal(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isBaselineAligned = false
    }

    fun label(
        value: CharSequence,
        size: Float,
        color: Int = text,
        bold: Boolean = false,
    ): TextView = TextView(context).apply {
        this.text = value
        textSize = size
        setTextColor(color)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    fun heading(value: CharSequence, size: Float, color: Int = text): TextView =
        label(value, size, color, bold = true).apply {
            if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
            setLineSpacing(0f, 1.04f)
        }

    fun card(featured: Boolean = false): LinearLayout = vertical().apply {
        background = if (featured) shape(hero, radius = 27) else shape(surface, radius = 20, stroke = outline)
        val inset = dp(if (featured) 20 else 14)
        setPaddingRelative(inset, inset, inset, inset)
    }

    fun button(
        label: CharSequence,
        filled: Boolean = false,
        quiet: Boolean = false,
        action: () -> Unit,
    ): Button = Button(context, null, android.R.attr.borderlessButtonStyle).apply {
        text = label
        isAllCaps = false
        textSize = 15f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        minHeight = dp(48)
        minimumHeight = dp(48)
        minWidth = dp(48)
        minimumWidth = dp(48)
        setPaddingRelative(dp(13), dp(7), dp(13), dp(7))
        val foreground = if (filled) ink else accent
        val fill = when {
            filled -> mint
            quiet -> Color.TRANSPARENT
            else -> accentSurface
        }
        setTextColor(
            ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(muted, foreground),
            ),
        )
        background = ripple(fill, foreground, radius = 13)
        stateListAnimator = null
        setOnClickListener { action() }
    }

    fun route(title: String, summary: String, action: () -> Unit): View = horizontal().apply {
        minimumHeight = dp(64)
        setPaddingRelative(dp(13), dp(8), dp(12), dp(8))
        background = ripple(Color.TRANSPARENT, accent, radius = 13)
        isFocusable = true
        contentDescription = "$title. $summary"
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Button::class.java.name
            }
        }
        setOnClickListener { action() }
        val labels = vertical().apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            addView(label(title, 16f, bold = true))
            addView(label(summary, 14f, muted), block(top = 1))
        }
        addView(labels, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        addView(label(if (rtl) "‹" else "›", 24f, accent).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })
    }

    fun divider(): View = View(context).apply {
        setBackgroundColor(outline)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun block(top: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(top)
        }

    fun shape(fill: Int, radius: Int, stroke: Int? = null): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    fun brandMark(): View = object : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            background = shape(hero, radius = 15)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val unit = width / 48f
            val top = (height - 22 * unit) / 2
            paint.color = mint
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = unit * 1.8f
            canvas.drawRoundRect(10 * unit, top, 38 * unit, top + 22 * unit, 4 * unit, 4 * unit, paint)
            paint.style = Paint.Style.FILL
            for (index in 0..3) {
                canvas.drawCircle((16 + 5.3f * index) * unit, top + 7 * unit, 1.1f * unit, paint)
                canvas.drawCircle((16 + 5.3f * index) * unit, top + 11 * unit, 1.1f * unit, paint)
            }
            canvas.drawRoundRect(18 * unit, top + 15 * unit, 30 * unit, top + 17.1f * unit, unit, unit, paint)
        }
    }

    private fun ripple(fill: Int, foreground: Int, radius: Int) = RippleDrawable(
        ColorStateList.valueOf((34 shl 24) or (foreground and 0x00ffffff)),
        shape(fill, radius),
        shape(Color.WHITE, radius),
    )

    private fun color(light: Int, dark: Int): Int = Color.BLACK or if (this.dark) dark else light
}
