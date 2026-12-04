package io.github.thameralgeria.ultrakeyboard.settings

import android.content.Context
import android.content.res.ColorStateList
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import io.github.thameralgeria.ultrakeyboard.R
import io.github.thameralgeria.ultrakeyboard.keyboard.KeyboardLayout
import io.github.thameralgeria.ultrakeyboard.keyboard.LayoutCatalog
import java.text.Normalizer
import java.util.Locale

internal class LanguagePicker(
    private val context: Context,
    private val style: SettingsStyle,
    private val preferences: KeyboardPreferences,
) {
    private val layoutsById = LayoutCatalog.layouts.associateBy { it.id }
    private val entries = LayoutCatalog.layouts.map { layout -> layout to searchableText(layout) }
    private val content = style.vertical()
    private lateinit var tabs: LinearLayout
    private var catalogTab = false
    private var search: EditText? = null
    private var query = ""

    fun addTo(body: LinearLayout) {
        body.addView(style.heading(context.getString(R.string.settings_language_title), 29f), style.block(top = 9))
        tabs = style.horizontal()
        body.addView(tabs, style.block(top = 13))
        body.addView(content, style.block(top = 13))
        selectTab(showCatalog = false)
    }

    private fun selectTab(showCatalog: Boolean) {
        if (!showCatalog) {
            search?.takeIf { it.hasFocus() }?.let { editor ->
                context.getSystemService(InputMethodManager::class.java)
                    ?.hideSoftInputFromWindow(editor.windowToken, 0)
                editor.clearFocus()
            }
        }
        catalogTab = showCatalog
        renderTabs()
        content.removeAllViews()
        if (showCatalog) addCatalog() else {
            search = null
            renderEnabled()
        }
    }

    private fun renderTabs() {
        tabs.removeAllViews()
        val activeCount = preferences.enabledIds().size
        val enabled = context.getString(R.string.settings_tab_enabled, activeCount)
        val available = context.getString(R.string.settings_tab_all, LayoutCatalog.layouts.size)
        tabs.addView(tab(enabled, selected = !catalogTab, showCatalog = false), LinearLayout.LayoutParams(0, WRAP, 1f))
        tabs.addView(tab(available, selected = catalogTab, showCatalog = true), LinearLayout.LayoutParams(0, WRAP, 1f).apply {
            marginStart = style.dp(7)
        })
    }

    private fun tab(label: String, selected: Boolean, showCatalog: Boolean): Button =
        style.button(label, filled = selected) {
            if (catalogTab != showCatalog) selectTab(showCatalog)
        }.apply { isSelected = selected }

    private fun renderEnabled() {
        content.removeAllViews()
        val current = preferences.currentId()
        val enabled = preferences.enabledIds().mapNotNull(layoutsById::get)
        layoutsById[current]?.let { content.addView(preview(it), style.block()) }
        val list = style.card()
        list.addView(
            style.heading(context.getString(R.string.settings_enabled_heading), 18f),
            style.block(),
        )
        enabled.forEachIndexed { index, layout ->
            if (index > 0) list.addView(style.divider())
            val name = displayName(layout)
            val active = layout.id == current
            val choice = style.button(name, filled = active, quiet = !active) {
                if (!active) {
                    preferences.setCurrentId(layout.id)
                    renderEnabled()
                }
            }.apply {
                isSelected = active
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                contentDescription = context.getString(
                    if (active) R.string.settings_active_layout else R.string.settings_use_layout,
                    name,
                )
                setPaddingRelative(style.dp(8), style.dp(6), style.dp(6), style.dp(6))
            }
            val row = style.horizontal()
            row.addView(choice, LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(
                reorderButton("↑", R.string.settings_move_up, name, index > 0) {
                    preferences.moveEnabled(layout.id, -1)
                    renderEnabled()
                },
                LinearLayout.LayoutParams(style.dp(48), WRAP).apply { marginStart = style.dp(3) },
            )
            row.addView(
                reorderButton("↓", R.string.settings_move_down, name, index < enabled.lastIndex) {
                    preferences.moveEnabled(layout.id, 1)
                    renderEnabled()
                },
                LinearLayout.LayoutParams(style.dp(48), WRAP).apply { marginStart = style.dp(3) },
            )
            list.addView(row, style.block(top = if (index == 0) 8 else 2))
        }
        content.addView(list, style.block(top = 11))
    }

    private fun preview(layout: KeyboardLayout): View = style.card(featured = true).apply {
        addView(
            style.label(context.getString(R.string.settings_preview_caption), 13f, style.mint, true),
            style.block(),
        )
        addView(style.heading(displayName(layout), 22f, style.heroText), style.block(top = 4))
        val keyboard = style.vertical().apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        for (keys in layout.rows) {
            val line = style.horizontal().apply { gravity = Gravity.CENTER }
            for (key in keys) {
                val keyLabel = style.label(previewText(key.text), 13f, style.heroText).apply {
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    background = style.shape(style.heroField, 5)
                }
                line.addView(keyLabel, LinearLayout.LayoutParams(0, style.dp(24), 1f).apply {
                    marginEnd = style.dp(2)
                    marginStart = style.dp(2)
                })
            }
            keyboard.addView(line, style.block(top = 4))
        }
        addView(keyboard, style.block(top = 8))
    }

    private fun previewText(text: String): String {
        val point = text.codePointAt(0)
        return when (Character.getType(point)) {
            Character.NON_SPACING_MARK.toInt(),
            Character.COMBINING_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt(),
            -> "◌$text"
            else -> text
        }
    }

    private fun addCatalog() {
        val results = style.vertical()
        val editor = EditText(context).apply {
            hint = context.getString(R.string.settings_search)
            setTextColor(style.text)
            setHintTextColor(style.muted)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine(true)
            minHeight = style.dp(52)
            background = style.shape(style.surface, radius = 14, stroke = style.outline)
            setPaddingRelative(style.dp(14), style.dp(7), style.dp(14), style.dp(7))
            setText(query)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(text: Editable?) {
                    query = text?.toString().orEmpty()
                    renderCatalog(results)
                }
            })
        }
        search = editor
        content.addView(editor, style.block())
        content.addView(results, style.block(top = 10))
        renderCatalog(results)
    }

    private fun renderCatalog(results: LinearLayout) {
        results.removeAllViews()
        val searchTerms = normalize(query.trim()).split(whitespace).filter(String::isNotEmpty)
        val visible = entries.filter { (_, text) -> searchTerms.all { it in text } }
            .map { it.first }
            .groupBy { it.languageName }
        if (visible.isEmpty()) {
            results.addView(
                style.label(context.getString(R.string.settings_no_matches), 15f, style.muted),
                style.block(top = 4),
            )
            return
        }

        val enabled = preferences.enabledIds().toSet()
        for ((language, group) in visible) {
            val card = style.card()
            card.addView(style.heading(language, 17f).apply {
                textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            }, style.block())
            for (layout in group) {
                val choice = CheckBox(context).apply {
                    text = layout.optionName
                    textSize = 16f
                    setTextColor(style.text)
                    buttonTintList = ColorStateList.valueOf(style.accent)
                    minHeight = style.dp(48)
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    isChecked = layout.id in enabled
                    setOnClickListener {
                        if (preferences.setEnabled(layout.id, isChecked)) {
                            renderTabs()
                        } else {
                            isChecked = true
                            Toast.makeText(context, R.string.settings_keep_one, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                card.addView(choice, style.block())
            }
            results.addView(card, style.block(top = 7))
        }
    }

    private fun reorderButton(
        symbol: String,
        description: Int,
        name: String,
        enabled: Boolean,
        action: () -> Unit,
    ) = style.button(symbol, quiet = true, action = action).apply {
        isEnabled = enabled
        contentDescription = context.getString(description, name)
        textSize = 19f
        setPadding(0, 0, 0, 0)
    }

    private fun displayName(layout: KeyboardLayout): String =
        context.getString(R.string.settings_layout_name, layout.languageName, layout.optionName)

    private fun searchableText(layout: KeyboardLayout): String {
        val locale = Locale.forLanguageTag(layout.languageTag)
        val uiLocale = context.resources.configuration.locales[0]
        val aliases = if (locale.language == "zh") "Mandarin المندرينية" else ""
        return normalize(
            listOf(
                layout.languageName,
                layout.optionName,
                locale.getDisplayLanguage(uiLocale),
                locale.getDisplayLanguage(Locale.ENGLISH),
                layout.languageTag,
                aliases,
            ).joinToString(" "),
        )
    }

    private fun normalize(text: String): String {
        return Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(combiningMarks, "")
    }

    private companion object {
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        val combiningMarks = Regex("\\p{M}+")
        val whitespace = Regex("\\s+")
    }
}
