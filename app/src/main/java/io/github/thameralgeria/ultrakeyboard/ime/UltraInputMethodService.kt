package io.github.thameralgeria.ultrakeyboard.ime

import android.content.Intent
import android.icu.text.BreakIterator
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import io.github.thameralgeria.ultrakeyboard.keyboard.LayoutCatalog
import io.github.thameralgeria.ultrakeyboard.pinyin.PinyinEngine
import io.github.thameralgeria.ultrakeyboard.settings.KeyboardPreferences
import io.github.thameralgeria.ultrakeyboard.settings.SettingsActivity
import java.io.IOException
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future

class UltraInputMethodService : InputMethodService(), KeyboardView.Listener {
    private lateinit var preferences: KeyboardPreferences
    private var keyboard: KeyboardView? = null
    private var profile = EditorProfile.from(0, 0)
    private var layout = LayoutCatalog.layouts.first()
    private val shift = ShiftController()
    private var symbols = false
    private var activeEditor = false
    private var selectionStart = -1
    private var selectionEnd = -1

    private val handler = Handler(Looper.getMainLooper())
    private val candidateWorker = Executors.newSingleThreadExecutor()
    private val pinyinEngine by lazy { PinyinEngine(applicationContext) }
    private var candidateTask: Future<*>? = null
    private var candidateGeneration = 0
    private var composing = ""
    private var composingSpanReported = false
    private var candidates = emptyList<String>()
    private var lookupPending = false
    private var commitAfterLookup: PinyinCommit? = null
    private val deferredKeys = ArrayDeque<() -> Unit>()

    override fun onCreate() {
        super.onCreate()
        preferences = KeyboardPreferences(this)
    }

    override fun onCreateInputView(): View {
        return KeyboardView(this, this).also {
            keyboard = it
            render()
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        if (restarting && composing.isNotEmpty()) currentInputConnection?.finishComposingText()
        clearEditorSession()
        activeEditor = true
        selectionStart = attribute.initialSelStart
        selectionEnd = attribute.initialSelEnd
        profile = EditorProfile.from(
            attribute.inputType,
            attribute.imeOptions,
            attribute.actionId,
            attribute.actionLabel?.toString(),
            attribute.hintLocales?.get(0)?.let {
                DecimalFormatSymbols.getInstance(it).decimalSeparator.toString()
            } ?: ".",
        )
        resetKeyboardState()
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        activeEditor = true
        if (selectedLayout().id != layout.id) {
            resetKeyboardState()
        } else {
            updateAutomaticShift(activeConnection())
            render()
        }
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        selectionStart = newSelStart
        selectionEnd = newSelEnd
        if (composing.isNotEmpty()) {
            val hasSpan = candidatesStart >= 0 && candidatesEnd >= 0
            val cursorLeftSpan = hasSpan && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)
            if (cursorLeftSpan || (!hasSpan && composingSpanReported) || newSelStart != newSelEnd) {
                activeConnection()?.finishComposingText()
                clearEditorSession()
            } else {
                composingSpanReported = hasSpan
            }
        }
        if (oldSelStart != newSelStart || oldSelEnd != newSelEnd) {
            refreshShift(activeConnection())
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        activeEditor = false
        clearEditorSession()
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        activeEditor = false
        clearEditorSession()
        super.onFinishInput()
    }

    override fun onDestroy() {
        activeEditor = false
        candidateTask?.cancel(true)
        candidateWorker.shutdownNow()
        handler.removeCallbacksAndMessages(null)
        keyboard = null
        super.onDestroy()
    }

    override fun onText(text: String) {
        if (deferKey { onText(text) }) return
        val connection = activeConnection() ?: return
        val pinyinText = text.length == 1 &&
            (text[0].lowercaseChar() in 'a'..'z' || text[0] in "üÜ'")
        if (layout.isPinyin && profile.compositionAllowed && !symbols &&
            pinyinText && (text != "'" || composing.isNotEmpty())
        ) {
            if (composing.length >= MAX_COMPOSING_LENGTH) finishComposition(connection)
            if (updateComposition(connection, composing + text)) {
                refreshShift(connection, consumed = true)
                return
            }
            finishComposition(connection)
        } else if (composing.isNotEmpty()) {
            if (lookupPending) {
                commitAfterLookup = PinyinCommit.BEFORE_LITERAL
                deferredKeys.addLast { onText(text) }
                return
            }
            commitPinyin(connection, PinyinCommit.BEFORE_LITERAL)
        }
        if (connection.commitText(text, 1)) {
            collapseKnownSelection()
            refreshShift(connection, consumed = true)
        } else {
            shift.clearTapSequence()
        }
    }

    override fun onSpace() {
        if (deferKey(::onSpace)) return
        val connection = activeConnection() ?: return
        if (composing.isNotEmpty()) {
            if (lookupPending) {
                commitAfterLookup = PinyinCommit.SPACE
                return
            }
            commitPinyin(connection, PinyinCommit.SPACE)
        } else {
            insertSpace(connection)
        }
        collapseKnownSelection()
        shift.clearTapSequence()
        refreshShift(connection)
    }

    override fun onDelete() {
        if (deferKey(::onDelete)) return
        val connection = activeConnection() ?: return
        shift.clearTapSequence()
        if (composing.isNotEmpty()) {
            if (updateComposition(connection, composing.dropLast(1))) return
            finishComposition(connection)
        }

        if (selectionStart >= 0 && selectionEnd >= 0 && selectionStart != selectionEnd) {
            if (!connection.commitText("", 1)) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            collapseKnownSelection()
            refreshShift(connection)
            return
        }

        if (!profile.sensitive) {
            val before = connection.getTextBeforeCursor(MAX_DELETION_CONTEXT, 0)?.toString()
            if (!before.isNullOrEmpty()) {
                val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
                iterator.setText(before)
                val end = iterator.last()
                val previous = iterator.previous()
                val completeBoundary = previous > 0 || (previous == 0 &&
                    before.length < MAX_DELETION_CONTEXT && !Character.isLowSurrogate(before[0]))
                if (completeBoundary &&
                    connection.deleteSurroundingText(end - previous, 0)
                ) {
                    refreshShift(connection)
                    return
                }
            }
        }
        if (!connection.deleteSurroundingTextInCodePoints(1, 0)) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
        refreshShift(connection)
    }

    override fun onEnter() {
        if (deferKey(::onEnter)) return
        val connection = activeConnection() ?: return
        val wasComposing = composing.isNotEmpty()
        finishComposition(connection)
        shift.clearTapSequence()
        if (wasComposing && profile.action == null) return
        val action = profile.action
        if (action != null && connection.performEditorAction(action)) return
        if (profile.lineBreakAllowed) {
            connection.commitText("\n", 1)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
        collapseKnownSelection()
        refreshShift(connection)
    }

    override fun onShift() {
        shift.tap(SystemClock.elapsedRealtime())
        render()
    }

    override fun onToggleSymbols() {
        if (deferKey(::onToggleSymbols)) return
        activeConnection()?.let(::finishComposition)
        symbols = !symbols
        shift.clearTapSequence()
        updateAutomaticShift(activeConnection())
        render()
    }

    override fun onNextLanguage() {
        if (deferKey(::onNextLanguage)) return
        val available = enabledLayouts()
        if (available.size <= 1) {
            onShowLanguages()
            return
        }
        val index = available.indexOfFirst { it.id == layout.id }
        onSelectLanguage(available[(index + 1) % available.size].id)
    }

    override fun onShowLanguages() {
        keyboard?.showLanguages(enabledLayouts(), layout.id)
    }

    override fun onSelectLanguage(id: String) {
        if (deferKey { onSelectLanguage(id) }) return
        if (enabledLayouts().none { it.id == id }) return
        activeConnection()?.let(::finishComposition)
        preferences.setCurrentId(id)
        resetKeyboardState()
    }

    override fun onOpenSettings() {
        finishEditorInteraction()
        startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onManageLanguages() {
        finishEditorInteraction()
        startActivity(
            Intent(this, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(SettingsActivity.OPEN_LAYOUTS, true),
        )
    }

    override fun onSwitchSystemKeyboard() {
        finishEditorInteraction()
        getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }

    override fun onCandidate(candidate: String) {
        val connection = activeConnection() ?: return
        if (composing.isEmpty() || candidate !in candidates) return
        if (connection.commitText(candidate, 1)) {
            clearComposition()
            collapseKnownSelection()
        } else {
            finishComposition(connection)
        }
    }

    private fun activeConnection(): InputConnection? {
        return currentInputConnection.takeIf { activeEditor }
    }

    private fun resetKeyboardState() {
        layout = selectedLayout()
        shift.reset()
        symbols = false
        updateAutomaticShift(activeConnection())
        render()
    }

    private fun selectedLayout() = enabledLayouts().let { enabled ->
        val current = preferences.currentId()
        enabled.firstOrNull { it.id == current } ?: enabled.first()
    }

    private fun enabledLayouts() = preferences.enabledIds().mapNotNull { id ->
        LayoutCatalog.layouts.firstOrNull { it.id == id }
    }.ifEmpty { listOf(LayoutCatalog.layouts.first()) }

    private fun render() {
        keyboard?.showKeyboard(
            layout = layout,
            profile = profile,
            shift = shift.state,
            symbols = symbols,
            themeMode = preferences.themeMode(),
            haptics = preferences.hapticsEnabled(),
            keyHeightDp = preferences.keyHeightDp(),
            candidates = candidates,
        )
    }

    private fun updateComposition(connection: InputConnection, text: String): Boolean {
        if (!connection.setComposingText(text, 1)) return false
        composing = text
        collapseKnownSelection()
        invalidateCandidates()
        if (text.isEmpty()) {
            connection.finishComposingText()
            composingSpanReported = false
            return true
        }
        val generation = candidateGeneration
        lookupPending = true
        candidateTask = candidateWorker.submit {
            val completed = try {
                pinyinEngine.candidates(text)
            } catch (_: IOException) {
                emptyList()
            }
            handler.post {
                if (activeEditor && generation == candidateGeneration && text == composing) {
                    lookupPending = false
                    candidates = completed
                    val pending = commitAfterLookup
                    if (pending == null) keyboard?.showCandidates(candidates)
                    else completeDeferredCommit(pending)
                }
            }
        }
        return true
    }

    private fun finishComposition(connection: InputConnection) {
        if (composing.isEmpty()) return
        connection.finishComposingText()
        clearComposition()
    }

    private fun finishEditorInteraction() {
        activeConnection()?.let(::finishComposition)
        deferredKeys.clear()
    }

    private fun clearComposition() {
        composing = ""
        composingSpanReported = false
        invalidateCandidates()
    }

    private fun clearEditorSession() {
        deferredKeys.clear()
        clearComposition()
    }

    private fun invalidateCandidates() {
        candidateGeneration++
        candidateTask?.cancel(true)
        candidateTask = null
        lookupPending = false
        commitAfterLookup = null
        if (candidates.isNotEmpty()) {
            candidates = emptyList()
            keyboard?.showCandidates(candidates)
        }
    }

    private fun deferKey(action: () -> Unit): Boolean {
        if (commitAfterLookup == null) return false
        deferredKeys.addLast(action)
        return true
    }

    private fun commitPinyin(connection: InputConnection, mode: PinyinCommit) {
        val candidate = candidates.firstOrNull()
        if (candidate != null && connection.commitText(candidate, 1)) {
            clearComposition()
        } else {
            finishComposition(connection)
            if (mode == PinyinCommit.SPACE) insertSpace(connection)
        }
    }

    private fun completeDeferredCommit(mode: PinyinCommit) {
        val connection = activeConnection()
        if (connection == null) {
            clearEditorSession()
            return
        }
        commitPinyin(connection, mode)
        collapseKnownSelection()
        shift.clearTapSequence()
        while (commitAfterLookup == null && deferredKeys.isNotEmpty()) {
            deferredKeys.removeFirst().invoke()
        }
    }

    private fun insertSpace(connection: InputConnection) {
        if (!connection.commitText(" ", 1)) sendDownUpKeyEvents(KeyEvent.KEYCODE_SPACE)
    }

    private fun refreshShift(connection: InputConnection?, consumed: Boolean = false) {
        val previous = shift.state
        if (consumed) shift.consume()
        updateAutomaticShift(connection)
        if (shift.state != previous) render()
    }

    private fun updateAutomaticShift(connection: InputConnection?) {
        val modes = profile.capitalizationModes
        shift.automatic = connection != null && modes != 0 && !symbols && !layout.isPinyin &&
            layout.rows.any { row -> row.any { key -> key.text.any { it.isLowerCase() || it.isUpperCase() } } } &&
            (modes and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0 ||
                connection.getCursorCapsMode(modes) and modes != 0)
    }

    private fun collapseKnownSelection() {
        if (selectionStart != selectionEnd) {
            // The editor will report the new cursor location via onUpdateSelection.
            selectionStart = -1
            selectionEnd = -1
        }
    }

    private companion object {
        const val MAX_COMPOSING_LENGTH = 32
        const val MAX_DELETION_CONTEXT = 128
    }

    private enum class PinyinCommit { SPACE, BEFORE_LITERAL }
}

internal enum class ShiftState { OFF, ON, LOCKED }

internal class ShiftController {
    var automatic = false
    private var manual: ShiftState? = null
    private var lastTap: Long? = null

    val state: ShiftState
        get() = manual ?: if (automatic) ShiftState.ON else ShiftState.OFF

    fun tap(now: Long) {
        if (state == ShiftState.LOCKED) {
            manual = ShiftState.OFF
            clearTapSequence()
            return
        }
        val previousTap = lastTap
        manual = when {
            previousTap != null && now - previousTap in 0..DOUBLE_TAP_INTERVAL_MS -> ShiftState.LOCKED
            state == ShiftState.OFF -> ShiftState.ON
            else -> ShiftState.OFF
        }
        lastTap = if (manual == ShiftState.LOCKED) null else now
    }

    fun consume() {
        if (manual != ShiftState.LOCKED) manual = null
        clearTapSequence()
    }

    fun clearTapSequence() {
        lastTap = null
    }

    fun reset() {
        automatic = false
        manual = null
        clearTapSequence()
    }

    private companion object {
        const val DOUBLE_TAP_INTERVAL_MS = 350L
    }
}
