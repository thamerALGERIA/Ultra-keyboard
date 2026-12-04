package io.github.thameralgeria.ultrakeyboard.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import io.github.thameralgeria.ultrakeyboard.R

/** The launcher screen and IME settings entry point. */
class SettingsActivity : Activity() {
    private lateinit var preferences: KeyboardPreferences
    private lateinit var style: SettingsStyle
    private val inputMethods by lazy { requireNotNull(getSystemService(InputMethodManager::class.java)) }
    private var languagesOpen = false
    private var keyboardEnabled = false
    private var keyboardSelected = false
    private var setupStatus: TextView? = null
    private var setupButton: Button? = null
    private var testField: EditText? = null
    private var testDraft = ""
    private var pageScroll: ScrollView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = KeyboardPreferences(this)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        if (savedInstanceState?.getBoolean(LANGUAGES_OPEN) == true) showLanguages() else showDashboard()
    }

    override fun onResume() {
        super.onResume()
        refreshSetupStatus()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshSetupStatus()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(LANGUAGES_OPEN, languagesOpen)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Uses the platform's back handling on older Android versions.")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (languagesOpen) showDashboard() else super.onBackPressed()
    }

    private fun showDashboard() {
        languagesOpen = false
        val body = newPage()
        val header = style.horizontal()
        header.addView(style.brandMark(), LinearLayout.LayoutParams(style.dp(48), style.dp(48)))
        header.addView(
            heading(getString(R.string.settings_app_name), 27f),
            LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = style.dp(13) },
        )
        body.addView(header, fullWidth())
        body.addView(setupCard(), fullWidth(top = 20))
        body.addView(languagesCard(), fullWidth(top = 12))
        body.addView(appearanceCard(), fullWidth(top = 12))
        refreshSetupStatus()
    }

    private fun showLanguages() {
        currentFocus?.let { inputMethods.hideSoftInputFromWindow(it.windowToken, 0) }
        languagesOpen = true
        setupStatus = null
        setupButton = null
        val body = newPage()
        LanguagePicker(this, style, preferences).addTo(body) {
            currentFocus?.let { inputMethods.hideSoftInputFromWindow(it.windowToken, 0) }
            showDashboard()
        }
    }

    private fun setupCard(): View = style.card(accented = true).apply {
        addView(heading(getString(R.string.settings_setup_heading), 21f), fullWidth())
        val status = style.label("", 15f, style.muted).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        setupStatus = status
        addView(status, fullWidth(top = 5))
        val action = style.button("", primary = true, action = ::configureKeyboard)
        setupButton = action
        addView(action, fullWidth(top = 13))

        val testLabel = style.label(getString(R.string.settings_test_label), 15f, bold = true)
        addView(testLabel, fullWidth(top = 16))
        val editor = EditText(this@SettingsActivity).apply {
            id = View.generateViewId()
            hint = getString(R.string.settings_test_hint)
            setTextColor(style.text)
            setHintTextColor(style.muted)
            textSize = 17f
            gravity = Gravity.TOP or Gravity.START
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            setMinLines(2)
            setMaxLines(4)
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            background = style.shape(style.field, radius = 14, stroke = style.outline)
            if (Build.VERSION.SDK_INT >= 29) textCursorDrawable?.mutate()?.setTint(style.accent)
            setPaddingRelative(style.dp(13), style.dp(11), style.dp(13), style.dp(11))
            setText(testDraft)
        }
        testField = editor
        testLabel.labelFor = editor.id
        addView(editor, fullWidth(top = 6))
    }

    private fun languagesCard(): View = style.card().apply {
        addView(heading(getString(R.string.settings_language_title), 20f), fullWidth())
        val enabledCount = preferences.enabledIds().size
        addView(
            style.label(resources.getQuantityString(R.plurals.settings_enabled_count, enabledCount, enabledCount), 15f, style.muted),
            fullWidth(top = 4),
        )
        addView(
            style.button(getString(R.string.settings_manage_layouts), action = ::showLanguages),
            fullWidth(top = 11),
        )
    }

    private fun appearanceCard(): View = style.card().apply {
        addView(heading(getString(R.string.settings_appearance), 20f), fullWidth())
        addView(
            style.button(
                getString(R.string.settings_theme_value, getString(themeLabel(preferences.themeMode()))),
                action = ::chooseTheme,
            ),
            fullWidth(top = 12),
        )
        val heightLabel = style.label(heightText(preferences.keyHeightDp()), 15f, bold = true)
        addView(heightLabel, fullWidth(top = 15))
        val seekBar = SeekBar(this@SettingsActivity).apply {
            val minHeightDp = KeyboardPreferences.MIN_KEY_HEIGHT
            id = View.generateViewId()
            max = KeyboardPreferences.MAX_KEY_HEIGHT - minHeightDp
            progress = preferences.keyHeightDp() - minHeightDp
            minimumHeight = style.dp(48)
            thumbTintList = ColorStateList.valueOf(style.accent)
            progressTintList = ColorStateList.valueOf(style.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit

                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    val newHeight = minHeightDp + value
                    heightLabel.text = heightText(newHeight)
                    if (fromUser) preferences.setKeyHeightDp(newHeight)
                }
            })
        }
        heightLabel.labelFor = seekBar.id
        addView(seekBar, fullWidth(top = 2))
        addView(style.divider())
        addView(
            Switch(this@SettingsActivity).apply {
                text = getString(R.string.settings_haptics)
                textSize = 16f
                setTextColor(style.text)
                minHeight = style.dp(48)
                val checked = intArrayOf(android.R.attr.state_checked)
                switchMinWidth = style.dp(44)
                thumbTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(style.accent, style.muted))
                trackTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(style.accentSurface, style.outline))
                isChecked = preferences.hapticsEnabled()
                setOnCheckedChangeListener { _, enabled -> preferences.setHapticsEnabled(enabled) }
            },
            fullWidth(top = 5),
        )
    }

    private fun configureKeyboard() {
        if (keyboardEnabled) {
            inputMethods.showInputMethodPicker()
        } else {
            try {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.settings_system_unavailable, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun refreshSetupStatus() {
        if (setupStatus == null) return
        val enabledIds = inputMethods.enabledInputMethodList
            .filter { it.packageName == packageName }
            .map { it.id }
        keyboardEnabled = enabledIds.isNotEmpty()
        val activeId = if (Build.VERSION.SDK_INT >= 34) {
            inputMethods.currentInputMethodInfo?.id
        } else {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }
        keyboardSelected = activeId in enabledIds
        val status = when {
            keyboardSelected -> R.string.settings_ready_status
            keyboardEnabled -> R.string.settings_select_status
            else -> R.string.settings_enable_status
        }
        val action = when {
            keyboardSelected -> R.string.settings_switch
            keyboardEnabled -> R.string.settings_select
            else -> R.string.settings_enable
        }
        setupStatus?.setText(status)
        setupButton?.setText(action)
    }

    private fun chooseTheme() {
        val modes = KeyboardPreferences.themeModes
        val labels = modes.map { getString(themeLabel(it)) }.toTypedArray()
        val dialogStyle = if (style.dark) {
            android.R.style.Theme_Material_Dialog_Alert
        } else {
            android.R.style.Theme_Material_Light_Dialog_Alert
        }
        AlertDialog.Builder(this, dialogStyle)
            .setTitle(R.string.settings_theme)
            .setSingleChoiceItems(labels, modes.indexOf(preferences.themeMode())) { dialog, index ->
                val scrollY = pageScroll?.scrollY ?: 0
                preferences.setThemeMode(modes[index])
                dialog.dismiss()
                showDashboard()
                pageScroll?.let { scroll -> scroll.post { scroll.scrollTo(0, scrollY) } }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun newPage(): LinearLayout {
        testField?.let { testDraft = it.text.toString() }
        testField = null
        style = SettingsStyle(this, preferences.themeMode())
        val body = style.vertical().apply {
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            isFocusableInTouchMode = true
            val side = style.dp(20 + (resources.configuration.screenWidthDp - 640).coerceAtLeast(0) / 2)
            setPaddingRelative(side, style.dp(18), side, style.dp(24))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(style.background)
            clipToPadding = true
            isFillViewport = true
            addView(body, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        pageScroll = scroll
        setContentView(scroll)
        applySystemBars(scroll)
        body.requestFocus()
        scroll.requestApplyInsets()
        return body
    }

    @Suppress("DEPRECATION")
    private fun applySystemBars(root: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (style.dark) 0 else bars, bars)
            root.setOnApplyWindowInsetsListener { view, insets ->
                val system = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                view.setPadding(system.left, system.top, system.right, maxOf(system.bottom, ime.bottom))
                insets
            }
        } else {
            window.statusBarColor = style.background
            window.navigationBarColor = style.background
            window.decorView.systemUiVisibility = if (style.dark) 0 else
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }

    private fun themeLabel(mode: String): Int = when (mode) {
        KeyboardPreferences.DARK -> R.string.settings_theme_dark
        KeyboardPreferences.LIGHT -> R.string.settings_theme_light
        else -> R.string.settings_theme_system
    }

    private fun heightText(height: Int): String = getString(R.string.settings_height, height)

    private fun heading(text: String, size: Float): TextView = style.label(text, size, bold = true).apply {
        if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    }

    private fun fullWidth(top: Int = 0) = LinearLayout.LayoutParams(MATCH, WRAP).apply {
        topMargin = style.dp(top)
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val LANGUAGES_OPEN = "languages-open"
    }
}
