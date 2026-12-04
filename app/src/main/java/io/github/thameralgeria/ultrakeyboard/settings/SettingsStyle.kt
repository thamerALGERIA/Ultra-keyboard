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
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
    val background = color(0xf3f6f4, 0x101918)
    val surface = color(0xffffff, 0x1a2624)
    val text = color(0x152622, 0xecf5ef)
    val muted = color(0x4d625b, 0xb2c8bf)
    val accent = color(0x076451, 0xa3ebd6)
    val onAccent = color(0xffffff, 0x09382d)
    val accentSurface = color(0xdbeee6, 0x213f35)
    val outline = color(0xd2e0d9, 0x3c5149)
    val field = color(0xf6f9f7, 0x131e1c)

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

    fun label(value: CharSequence, size: Float, color: Int = text, bold: Boolean = false): TextView {
        return TextView(context).apply {
            this.text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    }

    fun card(accented: Boolean = false): LinearLayout = vertical().apply {
        background = shape(if (accented) accentSurface else surface, radius = 22, stroke = outline)
        setPaddingRelative(dp(18), dp(17), dp(18), dp(17))
    }

    fun button(label: CharSequence, primary: Boolean = false, action: () -> Unit): Button {
        return Button(context, null, android.R.attr.borderlessButtonStyle).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            minHeight = dp(48)
            minimumHeight = dp(48)
            minWidth = dp(48)
            minimumWidth = dp(48)
            setPaddingRelative(dp(15), dp(8), dp(15), dp(8))
            setTextColor(
                ColorStateList(
                    arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                    intArrayOf(muted, if (primary) onAccent else accent),
                ),
            )
            background = RippleDrawable(
                ColorStateList.valueOf(withAlpha(if (primary) onAccent else accent, 34)),
                shape(if (primary) accent else accentSurface, radius = 15),
                shape(Color.WHITE, radius = 15),
            )
            stateListAnimator = null
            setOnClickListener { action() }
        }
    }

    fun divider(): View = View(context).apply {
        setBackgroundColor(outline)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun shape(fill: Int, radius: Int, stroke: Int? = null): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    fun brandMark(): View = object : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            background = shape(accent, radius = 16)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val unit = width / 48f
            val top = (height - 22 * unit) / 2
            paint.color = onAccent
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

    private fun color(light: Int, dark: Int): Int = Color.BLACK or if (this.dark) dark else light

    private fun withAlpha(color: Int, alpha: Int): Int = (alpha shl 24) or (color and 0x00ffffff)
}
