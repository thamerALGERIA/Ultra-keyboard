package io.github.thameralgeria.ultrakeyboard.settings

import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
    private val enabledSection = style.vertical()
    private val catalog = style.vertical()
    private var query = ""

    fun addTo(body: LinearLayout, back: () -> Unit) {
        body.addView(style.button(context.getString(R.string.settings_back), action = back))
        body.addView(
            style.label(context.getString(R.string.settings_language_title), 29f, bold = true).apply {
                if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
            },
            fullWidth(top = 15),
        )
        body.addView(
            style.label(context.getString(R.string.settings_language_detail), 15f, style.muted),
            fullWidth(top = 6),
        )

        val search = EditText(context).apply {
            hint = context.getString(R.string.settings_search)
            setTextColor(style.text)
            setHintTextColor(style.muted)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine(true)
            minHeight = style.dp(52)
            background = style.shape(style.field, radius = 15, stroke = style.outline)
            setPaddingRelative(style.dp(15), style.dp(7), style.dp(15), style.dp(7))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

                override fun afterTextChanged(text: Editable?) {
                    query = normalize(text.toString().trim())
                    enabledSection.visibility = if (query.isEmpty()) View.VISIBLE else View.GONE
                    renderCatalog()
                }
            })
        }
        body.addView(search, fullWidth(top = 16))
        body.addView(enabledSection, fullWidth(top = 22))
        body.addView(catalog, fullWidth(top = 22))
        renderEnabled()
        renderCatalog()
    }

    private fun renderEnabled() {
        enabledSection.removeAllViews()
        enabledSection.addView(
            style.label(context.getString(R.string.settings_enabled_heading), 19f, bold = true).apply {
                if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
            },
        )
        val list = style.card()
        val enabled = preferences.enabledIds().mapNotNull(layoutsById::get)
        enabled.forEachIndexed { index, layout ->
            if (index > 0) list.addView(style.divider())
            val name = displayName(layout)
            val row = style.horizontal().apply {
                minimumHeight = style.dp(56)
                addView(style.label(name, 16f), LinearLayout.LayoutParams(0, WRAP, 1f))
            }
            row.addView(
                reorderButton("↑", R.string.settings_move_up, name, index > 0) {
                    preferences.moveEnabled(layout.id, -1)
                    renderEnabled()
                },
                LinearLayout.LayoutParams(style.dp(48), WRAP).apply { marginStart = style.dp(5) },
            )
            row.addView(
                reorderButton("↓", R.string.settings_move_down, name, index < enabled.lastIndex) {
                    preferences.moveEnabled(layout.id, 1)
                    renderEnabled()
                },
                LinearLayout.LayoutParams(style.dp(48), WRAP).apply { marginStart = style.dp(5) },
            )
            list.addView(row, fullWidth())
        }
        enabledSection.addView(list, fullWidth(top = 8))
    }

    private fun renderCatalog() {
        catalog.removeAllViews()
        val visible = entries
            .filter { (_, text) -> query.isEmpty() || query.split(' ').all { it in text } }
            .map { it.first }
            .groupBy { it.languageName }
        if (visible.isEmpty()) {
            catalog.addView(
                style.label(context.getString(R.string.settings_no_matches), 16f, style.muted),
            )
            return
        }

        val enabled = preferences.enabledIds().toSet()
        if (query.isEmpty()) {
            catalog.addView(
                style.label(context.getString(R.string.settings_all_heading), 19f, bold = true).apply {
                    if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
                },
                fullWidth(),
            )
        }
        visible.forEach { (language, group) ->
            val card = style.card()
            card.addView(style.label(language, 18f, bold = true).apply {
                if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
                textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            })
            group.forEach { layout ->
                card.addView(
                    CheckBox(context).apply {
                        text = layout.optionName
                        textSize = 16f
                        setTextColor(style.text)
                        buttonTintList = ColorStateList.valueOf(style.accent)
                        minHeight = style.dp(48)
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        isChecked = layout.id in enabled
                        setOnClickListener {
                            if (preferences.setEnabled(layout.id, isChecked)) {
                                renderEnabled()
                            } else {
                                isChecked = true
                                Toast.makeText(context, R.string.settings_keep_one, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    fullWidth(),
                )
            }
            catalog.addView(card, fullWidth(top = 8))
        }
    }

    private fun reorderButton(
        symbol: String,
        description: Int,
        name: String,
        enabled: Boolean,
        action: () -> Unit,
    ) = style.button(symbol, action = action).apply {
        isEnabled = enabled
        contentDescription = context.getString(description, name)
        textSize = 20f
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

    private fun fullWidth(top: Int = 0) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply {
            topMargin = style.dp(top)
        }

    private companion object {
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        val combiningMarks = Regex("\\p{M}+")
    }
}
