package io.github.thameralgeria.ultrakeyboard.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.database.ContentObserver
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import io.github.thameralgeria.ultrakeyboard.R
import io.github.thameralgeria.ultrakeyboard.keyboard.LayoutCatalog

/** Launcher and the setup destination used by Android's keyboard settings. */
class SettingsActivity : Activity() {
    private lateinit var preferences: KeyboardPreferences
    private lateinit var style: SettingsStyle
    private val inputMethods by lazy { requireNotNull(getSystemService(InputMethodManager::class.java)) }
    private var page = Page.HOME
    private var startedFromKeyboard = false
    private var displayedSetup: SetupState? = null
    private var testField: EditText? = null
    private var activeLayoutLabel: TextView? = null
    private var testDraft = ""

    private val setupObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refreshSetup()
    }
    private val preferenceObserver = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        activeLayoutLabel?.text = activeLayoutText()
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = KeyboardPreferences(this)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        startedFromKeyboard = savedInstanceState?.getBoolean(KEYBOARD_ORIGIN) ?: opensLayouts(intent)
        val initialPage = savedInstanceState?.getString(SCREEN)?.let { value ->
            Page.entries.firstOrNull { it.name == value }
        } ?: if (startedFromKeyboard) Page.LANGUAGES else Page.HOME
        show(initialPage)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (opensLayouts(intent)) {
            startedFromKeyboard = true
            hideKeyboard()
            show(Page.LANGUAGES)
        }
    }

    override fun onStart() {
        super.onStart()
        for (setting in IME_SETTINGS) {
            contentResolver.registerContentObserver(Settings.Secure.getUriFor(setting), false, setupObserver)
        }
        preferences.observe(preferenceObserver)
    }

    override fun onStop() {
        preferences.stopObserving(preferenceObserver)
        contentResolver.unregisterContentObserver(setupObserver)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshSetup()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshSetup()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(SCREEN, page.name)
        outState.putBoolean(KEYBOARD_ORIGIN, startedFromKeyboard)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Preserves Activity back handling on older Android versions.")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (page == Page.HOME) super.onBackPressed() else leaveSubpage()
    }

    private fun show(destination: Page) {
        page = destination
        val body = newPage()
        when (destination) {
            Page.HOME -> showHome(body)
            Page.LANGUAGES -> {
                addBack(body)
                LanguagePicker(this, style, preferences).addTo(body)
            }
            Page.APPEARANCE -> {
                addBack(body)
                showAppearance(body)
            }
        }
    }

    private fun showHome(body: LinearLayout) {
        val state = setupState()
        displayedSetup = state
        val header = style.horizontal().apply {
            addView(style.brandMark(), LinearLayout.LayoutParams(style.dp(46), style.dp(46)))
            addView(
                style.heading(getString(R.string.settings_app_name), 25f),
                LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = style.dp(11) },
            )
        }
        body.addView(header, style.block())
        if (state == SetupState.READY) {
            body.addView(playground(), style.block(top = 17))
        } else {
            body.addView(setupPrompt(state), style.block(top = 17))
            body.addView(setupChecklist(state), style.block(top = 12))
        }

        val enabledCount = preferences.enabledIds().size
        val routes = style.card().apply {
            setPadding(style.dp(4), style.dp(4), style.dp(4), style.dp(4))
            addView(
                style.route(
                    getString(R.string.settings_language_title),
                    resources.getQuantityString(R.plurals.settings_enabled_count, enabledCount, enabledCount),
                ) { show(Page.LANGUAGES) },
                style.block(),
            )
            addView(style.divider())
            addView(
                style.route(
                    getString(R.string.settings_appearance),
                    getString(themeLabel(preferences.themeMode())),
                ) { show(Page.APPEARANCE) },
                style.block(),
            )
        }
        body.addView(routes, style.block(top = 12))
    }

    private fun setupPrompt(state: SetupState): View = style.card(featured = true).apply {
        val enable = state == SetupState.ENABLE
        val title = if (enable) R.string.settings_enable_title else R.string.settings_select_title
        val detail = if (enable) R.string.settings_enable_detail else R.string.settings_select_detail
        val action = if (enable) R.string.settings_enable else R.string.settings_select
        addView(style.heading(getString(title), 27f, style.heroText), style.block())
        addView(style.label(getString(detail), 16f, style.heroMuted), style.block(top = 7))
        addView(
            style.button(getString(action), filled = true) {
                if (enable) openAndroidInputSettings() else inputMethods.showInputMethodPicker()
            },
            style.block(top = 17),
        )
    }

    private fun setupChecklist(state: SetupState): View = style.card().apply {
        val steps = listOf(R.string.settings_step_enable, R.string.settings_step_select, R.string.settings_step_try)
        for ((index, label) in steps.withIndex()) {
            if (index > 0) addView(style.divider())
            val stateLabel = when {
                index < state.ordinal -> R.string.settings_step_done
                index == state.ordinal -> R.string.settings_step_now
                else -> R.string.settings_step_next
            }
            val marked = index <= state.ordinal
            val row = style.horizontal().apply {
                minimumHeight = style.dp(43)
                contentDescription = getString(R.string.settings_step_description, index + 1, getString(label), getString(stateLabel))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                addView(
                    style.label(if (index < state.ordinal) "✓" else getString(R.string.settings_step_number, index + 1), 14f, if (marked) style.accent else style.muted, true).apply {
                        gravity = Gravity.CENTER
                        background = style.shape(if (marked) style.accentSurface else style.field, radius = 9)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    },
                    LinearLayout.LayoutParams(style.dp(28), style.dp(28)),
                )
                addView(
                    style.label(getString(label), 15f, bold = index == state.ordinal).apply {
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    },
                    LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = style.dp(9) },
                )
                addView(style.label(getString(stateLabel), 13f, style.muted).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                })
            }
            addView(row, style.block())
        }
    }

    private fun playground(): View = style.card(featured = true).apply {
        addView(style.heading(getString(R.string.settings_test_label), 27f, style.heroText), style.block())
        activeLayoutLabel = style.label(activeLayoutText(), 15f, style.heroMuted).also {
            addView(it, style.block(top = 4))
        }
        val editor = EditText(this@SettingsActivity).apply {
            hint = getString(R.string.settings_test_hint)
            setTextColor(style.heroText)
            setHintTextColor(style.heroMuted)
            textSize = 18f
            minHeight = style.dp(74)
            maxLines = 3
            gravity = Gravity.TOP or Gravity.START
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            background = style.shape(style.heroField, radius = 15)
            if (Build.VERSION.SDK_INT >= 29) textCursorDrawable?.mutate()?.setTint(style.mint)
            setPaddingRelative(style.dp(13), style.dp(12), style.dp(13), style.dp(12))
            setText(testDraft)
        }
        testField = editor
        addView(editor, style.block(top = 12))

        val clear = style.button(getString(R.string.settings_test_clear), filled = true) { editor.text.clear() }
        clear.isEnabled = editor.text.isNotEmpty()
        clear.alpha = if (clear.isEnabled) 1f else 0.72f
        editor.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                clear.isEnabled = !s.isNullOrEmpty()
                clear.alpha = if (clear.isEnabled) 1f else 0.72f
            }
        })
        val controls = style.horizontal().apply {
            addView(clear, LinearLayout.LayoutParams(WRAP, WRAP))
            addView(
                style.label(getString(R.string.settings_keyboard_active), 14f, style.heroMuted).apply {
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                },
                LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = style.dp(7) },
            )
        }
        addView(controls, style.block(top = 10))
    }

    private fun showAppearance(body: LinearLayout) {
        body.addView(style.heading(getString(R.string.settings_appearance), 29f), style.block(top = 9))
        val appearance = style.card().apply {
            addView(style.heading(getString(R.string.settings_theme), 18f), style.block())
            val modes = style.horizontal()
            for (mode in KeyboardPreferences.themeModes) {
                val selected = mode == preferences.themeMode()
                val choice = style.button(getString(themeLabel(mode)), filled = selected) {
                    preferences.setThemeMode(mode)
                    show(Page.APPEARANCE)
                }.apply {
                    isSelected = selected
                    setPaddingRelative(style.dp(4), style.dp(7), style.dp(4), style.dp(7))
                }
                modes.addView(choice, LinearLayout.LayoutParams(0, WRAP, 1f).apply {
                    if (mode != KeyboardPreferences.SYSTEM) marginStart = style.dp(5)
                })
            }
            addView(modes, style.block(top = 8))

            val heightLabel = style.label(heightText(preferences.keyHeightDp()), 15f, bold = true)
            addView(heightLabel, style.block(top = 16))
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
                        val height = minHeightDp + value
                        heightLabel.text = heightText(height)
                        if (fromUser) preferences.setKeyHeightDp(height)
                    }
                })
            }
            heightLabel.labelFor = seekBar.id
            addView(seekBar, style.block(top = 2))
            addView(style.divider())
            addView(Switch(this@SettingsActivity).apply {
                text = getString(R.string.settings_haptics)
                textSize = 16f
                setTextColor(style.text)
                minHeight = style.dp(52)
                val checked = intArrayOf(android.R.attr.state_checked)
                switchMinWidth = style.dp(44)
                thumbTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(style.accent, style.muted))
                trackTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(style.accentSurface, style.outline))
                isChecked = preferences.hapticsEnabled()
                setOnCheckedChangeListener { _, enabled -> preferences.setHapticsEnabled(enabled) }
            }, style.block(top = 4))
        }
        body.addView(appearance, style.block(top = 14))
    }

    private fun addBack(body: LinearLayout) {
        val label = if (startedFromKeyboard) R.string.settings_done else R.string.settings_back
        body.addView(
            style.button(getString(label), quiet = true, action = ::leaveSubpage),
            LinearLayout.LayoutParams(WRAP, WRAP),
        )
    }

    private fun leaveSubpage() {
        hideKeyboard()
        if (startedFromKeyboard) finish() else show(Page.HOME)
    }

    private fun hideKeyboard() {
        currentFocus?.let { inputMethods.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun openAndroidInputSettings() {
        try {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.settings_system_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshSetup() {
        if (page == Page.HOME && displayedSetup != null && displayedSetup != setupState()) show(Page.HOME)
    }

    private fun setupState(): SetupState {
        val enabledIds = inputMethods.enabledInputMethodList.filter { it.packageName == packageName }.map { it.id }
        if (enabledIds.isEmpty()) return SetupState.ENABLE
        val current = if (Build.VERSION.SDK_INT >= 34) inputMethods.currentInputMethodInfo?.id else null
        val selected = current ?: Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        return if (selected in enabledIds) SetupState.READY else SetupState.SELECT
    }

    private fun activeLayoutText(): String {
        val active = LayoutCatalog.layouts.firstOrNull { it.id == preferences.currentId() }
        return if (active == null) getString(R.string.settings_keyboard_active) else
            getString(R.string.settings_layout_name, active.languageName, active.optionName)
    }

    private fun newPage(): LinearLayout {
        testField?.let { testDraft = it.text.toString() }
        testField = null
        activeLayoutLabel = null
        style = SettingsStyle(this, preferences.themeMode())
        val body = style.vertical().apply {
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            isFocusableInTouchMode = true
            val side = style.dp(16 + (resources.configuration.screenWidthDp - 600).coerceAtLeast(0) / 2)
            setPaddingRelative(side, style.dp(13), side, style.dp(24))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(style.background)
            isFillViewport = true
            addView(body, FrameLayout.LayoutParams(MATCH, WRAP))
        }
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

    private fun opensLayouts(intent: Intent?): Boolean = intent?.getBooleanExtra(OPEN_LAYOUTS, false) == true

    private fun themeLabel(mode: String): Int = when (mode) {
        KeyboardPreferences.DARK -> R.string.settings_theme_dark
        KeyboardPreferences.LIGHT -> R.string.settings_theme_light
        else -> R.string.settings_theme_system
    }

    private fun heightText(height: Int): String = getString(R.string.settings_height, height)

    private enum class Page { HOME, LANGUAGES, APPEARANCE }
    private enum class SetupState { ENABLE, SELECT, READY }

    companion object {
        const val OPEN_LAYOUTS = "io.github.thameralgeria.ultrakeyboard.OPEN_LAYOUTS"

        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private const val SCREEN = "settings-screen"
        private const val KEYBOARD_ORIGIN = "settings-keyboard-origin"
        private val IME_SETTINGS = listOf(
            Settings.Secure.ENABLED_INPUT_METHODS,
            Settings.Secure.DEFAULT_INPUT_METHOD,
        )
    }
}
