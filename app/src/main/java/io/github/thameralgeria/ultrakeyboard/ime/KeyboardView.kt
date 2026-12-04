package io.github.thameralgeria.ultrakeyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.thameralgeria.ultrakeyboard.R
import io.github.thameralgeria.ultrakeyboard.keyboard.KeySpec
import io.github.thameralgeria.ultrakeyboard.keyboard.KeyboardLayout
import io.github.thameralgeria.ultrakeyboard.keyboard.LayoutCatalog
import java.util.Locale
import kotlin.math.roundToInt

@SuppressLint("ViewConstructor") // The IME constructs this view with a live action listener.
class KeyboardView(
    context: Context,
    private val listener: Listener,
) : LinearLayout(context) {
    private val strip = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
    }
    private val rows = LinearLayout(context).apply {
        orientation = VERTICAL
    }
    private var panel: ScrollView? = null
    private var skin = Skin.light
    private var rowHeight = 50
    private var haptics = false
    private var alternativesOpen = false
    private var candidateItems = emptyList<String>()
    private var activeLayout: KeyboardLayout? = null
    private var symbolsPage = 0
    private var numberPad = false
    private var showKeyHints = true

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        setPadding(dp(5), dp(3), dp(5), dp(6))
        addView(strip, LayoutParams(LayoutParams.MATCH_PARENT, dp(49)))
        addView(rows, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        setOnApplyWindowInsetsListener { _, insets ->
            post(::updateNavigationPadding)
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestApplyInsets()
        post(::updateNavigationPadding)
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        post(::updateNavigationPadding)
    }

    @Suppress("DEPRECATION")
    private fun updateNavigationPadding() {
        if (!isAttachedToWindow || width == 0 || height == 0) return
        val origin = IntArray(2).also(::getLocationOnScreen)
        val (safeLeft, safeRight, safeBottom) = if (Build.VERSION.SDK_INT >= 30) {
            val metrics = context.getSystemService(WindowManager::class.java).maximumWindowMetrics
            val nav = metrics.windowInsets.getInsets(WindowInsets.Type.navigationBars())
            Triple(
                (metrics.bounds.left + nav.left - origin[0]).coerceIn(0, nav.left),
                (origin[0] + width - metrics.bounds.right + nav.right).coerceIn(0, nav.right),
                (origin[1] + height - metrics.bounds.bottom + nav.bottom).coerceIn(0, nav.bottom),
            )
        } else {
            val insets = rootWindowInsets ?: return
            val size = Point().also { display?.getRealSize(it) }
            if (size.x == 0 || size.y == 0) return
            Triple(
                (insets.systemWindowInsetLeft - origin[0]).coerceIn(0, insets.systemWindowInsetLeft),
                (origin[0] + width - size.x + insets.systemWindowInsetRight).coerceIn(0, insets.systemWindowInsetRight),
                (origin[1] + height - size.y + insets.systemWindowInsetBottom).coerceIn(0, insets.systemWindowInsetBottom),
            )
        }
        val left = dp(5) + safeLeft
        val right = dp(5) + safeRight
        val bottom = dp(6) + safeBottom
        if (paddingLeft != left || paddingRight != right || paddingBottom != bottom) {
            setPadding(left, dp(3), right, bottom)
        }
    }

    internal fun showKeyboard(
        layout: KeyboardLayout,
        profile: EditorProfile,
        shift: ShiftState,
        symbols: Boolean,
        themeMode: String,
        haptics: Boolean,
        keyHeightDp: Int,
        candidates: List<String>,
    ) {
        this.haptics = haptics
        this.alternativesOpen = false
        this.numberPad = profile.numberPad
        this.showKeyHints = !profile.sensitive
        if (!symbols || activeLayout?.id != layout.id) symbolsPage = 0
        activeLayout = layout
        val config = resources.configuration
        val systemDark = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        skin = if (themeMode == "dark" || (themeMode == "system" && systemDark)) Skin.dark else Skin.light
        rowHeight = if (config.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            // Leave room for the focused editor on short screens.
            keyHeightDp.coerceAtMost(((config.screenHeightDp * 0.59f - 55) / 4).toInt().coerceAtLeast(36))
        } else {
            keyHeightDp
        }
        setBackgroundColor(skin.base)
        strip.visibility = if (numberPad) View.GONE else View.VISIBLE
        hideLanguagePanel()
        showCandidates(candidates)
        renderRows(layout, profile, shift, symbols)
    }

    private fun renderRows(layout: KeyboardLayout, profile: EditorProfile, shift: ShiftState, symbols: Boolean) {
        rows.removeAllViews()

        when {
            profile.numberPad -> addNumberRows(profile)
            symbols -> {
                val symbolKeys = if (symbolsPage == 0) LayoutCatalog.symbolsFor(layout) else EXTRA_SYMBOLS
                addTextRows(symbolKeys, null, ShiftState.OFF)
            }
            else -> addTextRows(layout.rows, layout, shift)
        }

        if (!profile.numberPad) addBottomRow(layout, profile, shift, symbols)
    }

    internal fun showCandidates(candidates: List<String>) {
        candidateItems = candidates
        if (!alternativesOpen) renderStrip()
    }

    internal fun showLanguages(layouts: List<KeyboardLayout>, selected: String) {
        if (panel != null) {
            hideLanguagePanel()
            renderStrip()
            return
        }
        alternativesOpen = false
        renderStrip()
        val languageList = LinearLayout(context).apply {
            orientation = VERTICAL
        }
        val choose = ScrollView(context).apply {
            isFillViewport = true
            addView(languageList)
        }
        panel = choose
        val occupiedHeight = rows.height.takeIf { it > 0 } ?: dp(rowHeight * 4)
        addView(choose, LayoutParams(LayoutParams.MATCH_PARENT, occupiedHeight))
        rows.visibility = View.GONE
        layouts.forEach { layout ->
            val isSelected = layout.id == selected
            val label = "${layout.languageName} · ${layout.optionName}"
            val kind = if (isSelected) Kind.CONTROL else Kind.LETTER
            val item = button(label, label, kind, 16f) {
                listener.onSelectLanguage(layout.id)
            }.apply {
                this.isSelected = isSelected
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                setPadding(dp(16), 0, dp(16), 0)
                typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            languageList.addView(item, LayoutParams(LayoutParams.MATCH_PARENT, dp(48)).withMargins(4, 3))
        }
        languageList.addView(
            button(string(R.string.ime_manage_layouts), string(R.string.ime_manage_layouts), Kind.TOOLBAR, 15f) {
                listener.onManageLanguages()
            },
            LayoutParams(LayoutParams.MATCH_PARENT, dp(48)).withMargins(4, 3),
        )
        languageList.addView(
            button(string(R.string.ime_switch_keyboard), string(R.string.ime_switch_keyboard), Kind.TOOLBAR, 15f) {
                listener.onSwitchSystemKeyboard()
            }.apply {
                setPaddingRelative(dp(14), 0, dp(14), 0)
                setCompoundDrawablesRelative(
                    tintedIcon(R.drawable.ime_ic_keyboard, skin.subtle, dp(19)), null, null, null,
                )
            },
            LayoutParams(LayoutParams.MATCH_PARENT, dp(48)).withMargins(4, 3),
        )
        renderStrip()
    }

    private fun hideLanguagePanel() {
        panel?.let(::removeView)
        panel = null
        rows.visibility = View.VISIBLE
    }

    private fun renderStrip(alternatives: List<String> = emptyList()) {
        strip.removeAllViews()
        when {
            panel != null -> {
                toolbarLabel(string(R.string.ime_languages), null)
                toolbarIcon(R.drawable.ime_ic_close, R.string.ime_close) {
                    hideLanguagePanel()
                    renderStrip()
                }
                return
            }
            !alternativesOpen && candidateItems.isEmpty() -> {
                val layout = activeLayout
                if (layout != null && !numberPad) {
                    val label = string(R.string.ime_layout_title, layout.languageName, layout.optionName)
                    toolbarLabel(label, listener::onShowLanguages)
                } else {
                    strip.addView(View(context), LayoutParams(0, 1, 1f))
                }
                toolbarIcon(R.drawable.ime_ic_settings, R.string.ime_settings, listener::onOpenSettings)
                return
            }
        }
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val scrollItems = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
        }
        scroll.addView(scrollItems)
        strip.addView(scroll, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        val entries = if (alternativesOpen) alternatives else candidateItems
        entries.forEachIndexed { index, entry ->
            val kind = if (index == 0 && !alternativesOpen) Kind.HIGHLIGHT else Kind.LETTER
            val key = button(visibleKeyText(entry), string(R.string.ime_candidate, entry), kind, 18f) {
                if (alternativesOpen) {
                    alternativesOpen = false
                    listener.onText(entry)
                    renderStrip()
                } else {
                    listener.onCandidate(entry)
                }
            }.apply {
                minimumWidth = dp(44)
                setPadding(dp(12), 0, dp(12), 0)
            }
            scrollItems.addView(key, LayoutParams(LayoutParams.WRAP_CONTENT, dp(40)).withMargins(2, 1))
        }
        if (alternativesOpen) {
            toolbarIcon(R.drawable.ime_ic_close, R.string.ime_close) {
                alternativesOpen = false
                renderStrip()
            }
        } else {
            toolbarIcon(R.drawable.ime_ic_globe, R.string.ime_languages, listener::onShowLanguages)
        }
    }

    private fun toolbarLabel(label: String, action: (() -> Unit)?) {
        val summary = if (action == null) TextView(context).apply {
            text = label
            setTextColor(skin.ink)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setPaddingRelative(dp(10), 0, dp(10), 0)
        } else {
            button(label, string(R.string.ime_layout_picker, label), Kind.TOOLBAR, 14f, action).apply {
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                setPaddingRelative(dp(12), 0, dp(10), 0)
                setCompoundDrawablesRelative(
                    tintedIcon(R.drawable.ime_ic_globe, skin.subtle, dp(18)), null, null, null,
                )
                compoundDrawablePadding = dp(8)
            }
        }
        strip.addView(summary, LayoutParams(0, dp(44), 1f).withMargins(2, 1))
    }

    private fun toolbarIcon(icon: Int, description: Int, action: () -> Unit) {
        strip.addView(
            iconButton(icon, string(description), Kind.TOOLBAR, action),
            LayoutParams(dp(48), dp(44)).withMargins(2, 1),
        )
    }

    private fun addTextRows(keyRows: List<List<KeySpec>>, layout: KeyboardLayout?, shift: ShiftState) {
        val locale = layout?.languageTag?.let(Locale::forLanguageTag) ?: Locale.ROOT
        val widestRow = keyRows.maxOfOrNull { it.size } ?: return
        val hasShift = layout != null && keyRows.flatten().any {
            it.shiftedText != null || it.text.lowercase(locale) != it.text.uppercase(locale)
        }
        for ((index, keys) in keyRows.withIndex()) {
            val last = index == keyRows.lastIndex
            val row = addRow()
            val showShift = last && hasShift
            val controlWeight = 1.35f
            val controls = if (last) (if (showShift) 2 else 1) * controlWeight else 0f
            val insetWeight = ((widestRow - keys.size - controls) / 2f).coerceAtLeast(0f)
            if (insetWeight > 0f) addGap(row, insetWeight)

            if (showShift) {
                val shiftDescription = when (shift) {
                    ShiftState.OFF -> R.string.ime_shift
                    ShiftState.ON -> R.string.ime_shift_on
                    ShiftState.LOCKED -> R.string.ime_shift_locked
                }
                val icon = if (shift == ShiftState.LOCKED) R.drawable.ime_ic_caps else R.drawable.ime_ic_shift
                val kind = if (shift == ShiftState.OFF) Kind.CONTROL else Kind.HIGHLIGHT
                addKey(row, iconButton(icon, string(shiftDescription), kind, listener::onShift), controlWeight)
            }

            keys.forEach { spec ->
                val text = if (shift == ShiftState.OFF) spec.text else spec.shiftedText ?: spec.text.uppercase(locale)
                val alternatives = if (shift == ShiftState.OFF) spec.alternatives else
                    spec.alternatives.map { it.uppercase(locale) }.distinct()
                val key = button(visibleKeyText(text), text, Kind.LETTER, if (keys.size >= 11) 19f else 21f) {
                    listener.onText(text)
                }
                key.textLocale = locale
                val options = alternatives.filterNot { it == text }
                if (options.isNotEmpty()) {
                    if (showKeyHints) key.hintGlyph = options.first().takeIf { it.codePointCount(0, it.length) == 1 }
                        ?.let(::visibleKeyText) ?: "·"
                    key.setOnLongClickListener {
                        pressFeedback()
                        alternativesOpen = true
                        renderStrip(options)
                        true
                    }
                    addLongClickDescription(key, R.string.ime_key_alternatives)
                }
                addKey(row, key)
            }

            if (last) addKey(row, deleteButton(), controlWeight)
            if (insetWeight > 0f) addGap(row, insetWeight)
        }
    }

    private fun addNumberRows(profile: EditorProfile) {
        val expanded = profile.signed || profile.decimal || profile.phonePad || profile.dateTimePad
        LayoutCatalog.numbers.dropLast(1).forEachIndexed { index, specs ->
            val row = addRow()
            specs.forEach { addNumberKey(row, it.text) }
            if (expanded) {
                when {
                    profile.dateTimePad -> addNumberKey(row, listOf("/", ":", "-")[index])
                    index == 0 -> addKey(row, deleteButton())
                    index == 1 && profile.phonePad -> addNumberKey(row, "+")
                    else -> addGap(row, 1f)
                }
            }
        }
        val bottom = addRow()
        when {
            profile.phonePad -> addNumberKey(bottom, "*")
            profile.signed -> addNumberKey(bottom, "-")
            expanded && !profile.dateTimePad -> addGap(bottom, 1f)
            else -> addKey(bottom, deleteButton())
        }
        addNumberKey(bottom, "0")
        if (expanded) {
            when {
                profile.phonePad -> addNumberKey(bottom, "#")
                profile.dateTimePad -> addNumberKey(bottom, ".")
                profile.decimal -> addNumberKey(bottom, profile.decimalSeparator)
                else -> addGap(bottom, 1f)
            }
        }
        addKey(bottom, enterButton(profile))
    }

    private fun addNumberKey(row: LinearLayout, value: String) {
        addKey(row, button(value, value, Kind.LETTER, 22f) { listener.onText(value) })
    }

    private fun addBottomRow(layout: KeyboardLayout, profile: EditorProfile, shift: ShiftState, symbols: Boolean) {
        val row = addRow()
        val toggle = if (symbols) R.string.ime_letters else R.string.ime_symbols
        addKey(row, button(if (symbols) "ABC" else "123", string(toggle), Kind.CONTROL, 14f, listener::onToggleSymbols), 1.35f)
        if (symbols) {
            val label = if (symbolsPage == 0) "#+=" else "?123"
            addKey(row, button(label, string(R.string.ime_more_symbols), Kind.CONTROL, 14f) {
                symbolsPage = 1 - symbolsPage
                renderRows(layout, profile, shift, symbols)
            })
        } else {
            val language = iconButton(R.drawable.ime_ic_globe, string(R.string.ime_next_language), Kind.CONTROL, listener::onNextLanguage)
            language.setOnLongClickListener {
                pressFeedback()
                listener.onShowLanguages()
                true
            }
            addLongClickDescription(language, R.string.ime_languages)
            addKey(row, language)
        }

        val pinyinMode = layout.isPinyin && profile.compositionAllowed && !symbols
        val comma = if (layout.languageTag.startsWith("ar") || layout.languageTag.startsWith("ur")) "،" else ","
        val punctuation = if (pinyinMode) "'" else comma
        addKey(row, button(punctuation, punctuation, Kind.CONTROL, 20f) { listener.onText(punctuation) }, 0.8f)
        addKey(
            row,
            button(string(R.string.ime_space_label), string(R.string.ime_space, layout.languageName), Kind.LETTER, 13f, listener::onSpace),
            4.6f,
        )
        addKey(row, button(".", ".", Kind.CONTROL, 20f) { listener.onText(".") }, 0.8f)
        addKey(row, enterButton(profile), 1.9f)
    }

    private fun addLongClickDescription(view: View, actionName: Int) {
        view.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.addAction(AccessibilityNodeInfo.AccessibilityAction(
                    AccessibilityNodeInfo.ACTION_LONG_CLICK,
                    string(actionName),
                ))
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility") // Button handles clicks, long clicks and accessibility.
    private fun deleteButton(): Button {
        val key = iconButton(R.drawable.ime_ic_backspace, string(R.string.ime_delete), Kind.CONTROL, listener::onDelete)
        val repeat = object : Runnable {
            override fun run() {
                if (key.isPressed && key.isAttachedToWindow) {
                    listener.onDelete()
                    key.postDelayed(this, DELETE_REPEAT_MS)
                }
            }
        }
        key.setOnLongClickListener {
            listener.onDelete()
            if (key.isPressed) key.postDelayed(repeat, DELETE_REPEAT_MS)
            true
        }
        key.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                key.removeCallbacks(repeat)
            }
            false
        }
        return key
    }

    private fun enterButton(profile: EditorProfile): Button {
        val description = profile.actionLabel ?: string(profile.actionLabelResource)
        if (profile.action == null) {
            return iconButton(R.drawable.ime_ic_enter, description, Kind.ACCENT, listener::onEnter)
        }
        return button(description, description, Kind.ACCENT, 13f, listener::onEnter).apply {
            setAutoSizeTextTypeUniformWithConfiguration(10, 13, 1, TypedValue.COMPLEX_UNIT_SP)
        }
    }

    private fun addRow(): LinearLayout {
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
        rows.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, dp(rowHeight)))
        return row
    }

    private fun addKey(row: LinearLayout, key: Button, weight: Float = 1f) {
        row.addView(key, LayoutParams(0, LayoutParams.MATCH_PARENT, weight).withMargins(2, 2))
    }

    private fun addGap(row: LinearLayout, weight: Float) {
        row.addView(View(context), LayoutParams(0, 1, weight))
    }

    private fun button(label: String, description: String, kind: Kind, textSize: Float, action: () -> Unit): KeyButton {
        return KeyButton(context, skin.subtle).apply {
            isAllCaps = false
            gravity = Gravity.CENTER
            text = label
            contentDescription = description
            typeface = if (kind == Kind.LETTER) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
            setTextColor(if (kind == Kind.ACCENT) skin.onAccent else skin.ink)
            setPadding(0, 0, 0, 0)
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = true
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            stateListAnimator = null
            backgroundTintList = null
            background = keyBackground(kind)
            isHapticFeedbackEnabled = haptics
            isSoundEffectsEnabled = false
            setOnClickListener {
                if (alternativesOpen && (parent as? View)?.parent === rows) {
                    alternativesOpen = false
                    renderStrip()
                }
                pressFeedback()
                action()
            }
        }
    }

    private fun iconButton(icon: Int, description: String, kind: Kind, action: () -> Unit): KeyButton =
        button("", description, kind, 16f, action).apply {
            val tint = if (kind == Kind.ACCENT) skin.onAccent else skin.ink
            glyph = tintedIcon(icon, tint, dp(21))
        }

    private fun tintedIcon(icon: Int, tint: Int, size: Int): Drawable? =
        context.getDrawable(icon)?.mutate()?.apply {
            setTint(tint)
            setBounds(0, 0, size, size)
        }

    private fun keyBackground(kind: Kind): RippleDrawable {
        val keyColor = when (kind) {
            Kind.LETTER -> skin.key
            Kind.CONTROL -> skin.control
            Kind.TOOLBAR -> skin.toolbar
            Kind.HIGHLIGHT -> skin.highlight
            Kind.ACCENT -> skin.accent
        }
        val body = GradientDrawable().apply {
            cornerRadius = dp(if (kind == Kind.TOOLBAR) 13 else 9).toFloat()
            setColor(keyColor)
        }
        return RippleDrawable(ColorStateList.valueOf(skin.press), body, null)
    }

    private fun pressFeedback() {
        if (haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun visibleKeyText(value: String): String {
        if (value.isEmpty()) return value
        val type = Character.getType(value.codePointAt(0))
        return if (type in COMBINING_MARKS) "◌$value" else value
    }

    private fun string(resource: Int, vararg arguments: Any): String = resources.getString(resource, *arguments)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun LayoutParams.withMargins(horizontal: Int, vertical: Int) = apply {
        setMargins(dp(horizontal), dp(vertical), dp(horizontal), dp(vertical))
    }

    interface Listener {
        fun onText(text: String)
        fun onSpace()
        fun onDelete()
        fun onEnter()
        fun onShift()
        fun onToggleSymbols()
        fun onNextLanguage()
        fun onShowLanguages()
        fun onSelectLanguage(id: String)
        fun onOpenSettings()
        fun onManageLanguages() = onOpenSettings()
        fun onSwitchSystemKeyboard()
        fun onCandidate(candidate: String)
    }

    private inner class KeyButton(context: Context, hintColor: Int) : Button(context) {
        var glyph: Drawable? = null
        var hintGlyph: String? = null
        private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hintColor
            textAlign = Paint.Align.RIGHT
            textSize = dp(10).toFloat()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            glyph?.let { icon ->
                canvas.save()
                canvas.translate((width - icon.bounds.width()) / 2f, (height - icon.bounds.height()) / 2f)
                icon.draw(canvas)
                canvas.restore()
            }
            hintGlyph?.let { hint ->
                canvas.drawText(hint, width - dp(4).toFloat(), dp(2) - hintPaint.ascent(), hintPaint)
            }
        }
    }

    private enum class Kind { LETTER, CONTROL, TOOLBAR, HIGHLIGHT, ACCENT }

    private data class Skin(
        val base: Int,
        val key: Int,
        val control: Int,
        val toolbar: Int,
        val ink: Int,
        val subtle: Int,
        val accent: Int,
        val onAccent: Int,
        val highlight: Int,
        val press: Int,
    ) {
        companion object {
            val light = Skin(
                0xFFE8EFED.toInt(), 0xFFFFFFFF.toInt(), 0xFFD5E3DF.toInt(), 0xFFEDF5F2.toInt(),
                0xFF142B27.toInt(), 0xFF496861.toInt(), 0xFF075E50.toInt(), 0xFFFFFFFF.toInt(),
                0xFFC7EBDC.toInt(), 0x33408273,
            )
            val dark = Skin(
                0xFF111B19.toInt(), 0xFF243632.toInt(), 0xFF304943.toInt(), 0xFF1A2926.toInt(),
                0xFFF1FAF6.toInt(), 0xFFA9C9BE.toInt(), 0xFF8AE1C3.toInt(), 0xFF08372B.toInt(),
                0xFF355E51.toInt(), 0x4497E4CC,
            )
        }
    }

    private companion object {
        const val DELETE_REPEAT_MS = 65L
        val EXTRA_SYMBOLS = listOf(
            listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "§"),
            listOf("£", "¢", "€", "¥", "₹", "^", "°", "=", "{", "}"),
            listOf("\\", "%", "_", "[", "]", "<", ">", "©", "®"),
        ).map { row -> row.map { KeySpec(it) } }
        val COMBINING_MARKS = setOf(
            Character.NON_SPACING_MARK.toInt(),
            Character.COMBINING_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt(),
        )
    }
}
