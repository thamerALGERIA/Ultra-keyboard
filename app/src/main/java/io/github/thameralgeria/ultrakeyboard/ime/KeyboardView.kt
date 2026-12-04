package io.github.thameralgeria.ultrakeyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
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

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        setPadding(dp(3), dp(3), dp(3), dp(3))
        addView(strip, LayoutParams(LayoutParams.MATCH_PARENT, dp(41)))
        addView(rows, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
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
        val config = resources.configuration
        val systemDark = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        skin = if (themeMode == "dark" || (themeMode == "system" && systemDark)) Skin.dark else Skin.light
        rowHeight = if (config.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            // Leave room for the focused editor on short screens.
            keyHeightDp.coerceAtMost(((config.screenHeightDp * 0.59f - 47) / 5).toInt().coerceAtLeast(34))
        } else {
            keyHeightDp
        }
        setBackgroundColor(skin.base)
        hideLanguagePanel()
        showCandidates(candidates)
        rows.removeAllViews()

        when {
            profile.numberPad -> addNumberRows(profile)
            symbols -> addTextRows(LayoutCatalog.symbols, null, ShiftState.OFF)
            else -> addTextRows(layout.rows, layout, shift)
        }

        if (!profile.numberPad) addBottomRow(layout, profile, symbols)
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
            val item = button(label, label, Kind.CANDIDATE, 16f) {
                listener.onSelectLanguage(layout.id)
            }.apply {
                this.isSelected = isSelected
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                setPadding(dp(16), 0, dp(16), 0)
                if (isSelected) background = keyBackground(Kind.ACCENT)
            }
            languageList.addView(item, LayoutParams(LayoutParams.MATCH_PARENT, dp(48)).withMargins(4, 3))
        }
        languageList.addView(
            button(string(R.string.ime_settings), string(R.string.ime_settings), Kind.CONTROL, 15f) {
                listener.onOpenSettings()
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
        entries.forEach { entry ->
            val key = button(visibleKeyText(entry), string(R.string.ime_candidate, entry), Kind.CANDIDATE, 16f) {
                if (alternativesOpen) {
                    alternativesOpen = false
                    listener.onText(entry)
                    renderStrip()
                } else {
                    listener.onCandidate(entry)
                }
            }.apply {
                minWidth = dp(44)
                setPadding(dp(10), 0, dp(10), 0)
            }
            scrollItems.addView(key, LayoutParams(LayoutParams.WRAP_CONTENT, dp(35)).withMargins(2, 1))
        }
        if (alternativesOpen || panel != null) {
            toolbarButton("×", R.string.ime_close) {
                alternativesOpen = false
                hideLanguagePanel()
                renderStrip()
            }
        } else {
            toolbarButton("⌨", R.string.ime_switch_keyboard, listener::onSwitchSystemKeyboard)
            toolbarButton("⚙", R.string.ime_settings, listener::onOpenSettings)
        }
    }

    private fun toolbarButton(label: String, description: Int, action: () -> Unit) {
        strip.addView(
            button(label, string(description), Kind.CANDIDATE, 21f, action),
            LayoutParams(dp(41), dp(36)).withMargins(2, 1),
        )
    }

    private fun addTextRows(keyRows: List<List<KeySpec>>, layout: KeyboardLayout?, shift: ShiftState) {
        val locale = layout?.languageTag?.let(Locale::forLanguageTag) ?: Locale.ROOT
        val widestRow = keyRows.maxOfOrNull { it.size } ?: return
        for ((index, keys) in keyRows.withIndex()) {
            val last = index == keyRows.lastIndex
            val row = addRow()
            val showShift = last && layout != null &&
                keyRows.any { line -> line.any { key -> key.shiftedText != null || key.text.lowercase(locale) != key.text.uppercase(locale) } }
            val controlWeight = (widestRow - keys.size).coerceAtLeast(2) / 2f

            if (showShift) {
                val shiftDescription = when (shift) {
                    ShiftState.OFF -> R.string.ime_shift
                    ShiftState.ON -> R.string.ime_shift_on
                    ShiftState.LOCKED -> R.string.ime_shift_locked
                }
                val mark = if (shift == ShiftState.LOCKED) "⇪" else "⇧"
                addKey(row, button(mark, string(shiftDescription), Kind.CONTROL, 21f, listener::onShift), controlWeight)
            }

            keys.forEach { spec ->
                val text = if (shift == ShiftState.OFF) spec.text else spec.shiftedText ?: spec.text.uppercase(locale)
                val alternatives = if (shift == ShiftState.OFF) spec.alternatives else
                    spec.alternatives.map { it.uppercase(locale) }.distinct()
                val key = button(visibleKeyText(text), text, Kind.LETTER, 21f) { listener.onText(text) }
                key.textLocale = locale
                if (alternatives.isNotEmpty()) {
                    key.setOnLongClickListener {
                        pressFeedback()
                        alternativesOpen = true
                        renderStrip(alternatives.filterNot { alternative -> alternative == text })
                        true
                    }
                    addLongClickDescription(key, R.string.ime_key_alternatives)
                }
                addKey(row, key)
            }

            if (last) addKey(row, deleteButton(), controlWeight)
        }
    }

    private fun addNumberRows(profile: EditorProfile) {
        val keyRows = LayoutCatalog.numbers
        keyRows.forEachIndexed { index, specs ->
            val row = addRow()
            val last = index == keyRows.lastIndex
            if (last && profile.signed) addNumberKey(row, "-")
            if (last && profile.phonePad) {
                addNumberKey(row, "*")
                addNumberKey(row, "#")
                addNumberKey(row, "+")
            }
            if (last && profile.dateTimePad) listOf("/", ":", "-", ".").forEach { addNumberKey(row, it) }
            specs.forEach { addNumberKey(row, it.text) }
            if (last && profile.decimal) addNumberKey(row, profile.decimalSeparator)
            if (last) {
                addKey(row, deleteButton())
                addKey(row, enterButton(profile))
            }
        }
    }

    private fun addNumberKey(row: LinearLayout, value: String) {
        addKey(row, button(value, value, Kind.LETTER, 22f) { listener.onText(value) })
    }

    private fun addBottomRow(layout: KeyboardLayout, profile: EditorProfile, symbols: Boolean) {
        val row = addRow()
        val toggle = if (symbols) R.string.ime_letters else R.string.ime_symbols
        addKey(row, button(if (symbols) string(toggle) else "?123", string(toggle), Kind.CONTROL, 13f, listener::onToggleSymbols), 1.35f)
        val language = button("◎", string(R.string.ime_languages), Kind.CONTROL, 21f, listener::onNextLanguage)
        language.setOnLongClickListener {
            pressFeedback()
            listener.onShowLanguages()
            true
        }
        addLongClickDescription(language, R.string.ime_languages)
        addKey(row, language)

        val pinyinMode = layout.isPinyin && profile.compositionAllowed && !symbols
        val comma = if (layout.languageTag.startsWith("ar") || layout.languageTag.startsWith("ur")) "،" else ","
        val punctuation = if (pinyinMode) "'" else comma
        addKey(row, button(punctuation, punctuation, Kind.CONTROL, 20f) { listener.onText(punctuation) }, 0.8f)
        addKey(
            row,
            button(layout.languageName, string(R.string.ime_space, layout.languageName), Kind.LETTER, 14f, listener::onSpace),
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

    private fun deleteButton() =
        button("⌫", string(R.string.ime_delete), Kind.CONTROL, 21f, listener::onDelete)

    private fun enterButton(profile: EditorProfile): Button {
        val description = profile.actionLabel ?: string(profile.actionLabelResource)
        val label = if (profile.action == null) "↵" else description
        return button(label, description, Kind.ACCENT, if (profile.action == null) 21f else 12f, listener::onEnter)
    }

    private fun addRow(): LinearLayout {
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
        rows.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, dp(rowHeight)))
        return row
    }

    private fun addKey(row: LinearLayout, key: Button, weight: Float = 1f) {
        row.addView(key, LayoutParams(0, LayoutParams.MATCH_PARENT, weight).withMargins(2, 2))
    }

    private fun button(label: String, description: String, kind: Kind, textSize: Float, action: () -> Unit): Button {
        return Button(context).apply {
            isAllCaps = false
            gravity = Gravity.CENTER
            text = label
            contentDescription = description
            typeface = if (kind == Kind.ACCENT || kind == Kind.CONTROL) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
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
                if (alternativesOpen && parent !== strip && kind != Kind.CANDIDATE) {
                    alternativesOpen = false
                    renderStrip()
                }
                pressFeedback()
                action()
            }
        }
    }

    private fun keyBackground(kind: Kind): RippleDrawable {
        val keyColor = when (kind) {
            Kind.LETTER -> skin.key
            Kind.CONTROL -> skin.control
            Kind.CANDIDATE -> skin.strip
            Kind.ACCENT -> skin.accent
        }
        val body = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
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
        fun onSwitchSystemKeyboard()
        fun onCandidate(candidate: String)
    }

    private enum class Kind { LETTER, CONTROL, CANDIDATE, ACCENT }

    private data class Skin(
        val base: Int,
        val key: Int,
        val control: Int,
        val strip: Int,
        val ink: Int,
        val accent: Int,
        val onAccent: Int,
        val press: Int,
    ) {
        companion object {
            val light = Skin(
                0xFFE2EBE9.toInt(), 0xFFFFFFFF.toInt(), 0xFFC9DBD7.toInt(), 0xFFCFDFDB.toInt(),
                0xFF152925.toInt(), 0xFF006A60.toInt(), 0xFFFFFFFF.toInt(), 0x33286354,
            )
            val dark = Skin(
                0xFF132521.toInt(), 0xFF263B35.toInt(), 0xFF345049.toInt(), 0xFF27443D.toInt(),
                0xFFF1FAF6.toInt(), 0xFF86E7C8.toInt(), 0xFF062C23.toInt(), 0x4497E4CC,
            )
        }
    }

    private companion object {
        val COMBINING_MARKS = setOf(
            Character.NON_SPACING_MARK.toInt(),
            Character.COMBINING_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt(),
        )
    }
}
