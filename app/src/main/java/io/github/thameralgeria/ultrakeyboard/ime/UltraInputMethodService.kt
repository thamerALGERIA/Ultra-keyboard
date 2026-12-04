package io.github.thameralgeria.ultrakeyboard.ime

import android.content.Intent
import android.icu.text.BreakIterator
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import io.github.thameralgeria.ultrakeyboard.pinyin.PinyinEngine
import io.github.thameralgeria.ultrakeyboard.settings.KeyboardPreferences
import io.github.thameralgeria.ultrakeyboard.settings.SettingsActivity
import io.github.thameralgeria.ultrakeyboard.keyboard.LayoutCatalog
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future

class UltraInputMethodService : InputMethodService(), KeyboardView.Listener {
    private lateinit var preferences: KeyboardPreferences
    private var keyboard: KeyboardView? = null
    private var profile = EditorProfile.from(0, 0)
    private var layout = LayoutCatalog.layouts.first()
    private var shift = ShiftState.OFF
    private var lastShiftAt = 0L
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
        render()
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
        if (composing.isEmpty()) return
        val hasSpan = candidatesStart >= 0 && candidatesEnd >= 0
        val cursorLeftSpan = hasSpan && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)
        if (cursorLeftSpan || (!hasSpan && composingSpanReported) || newSelStart != newSelEnd) {
            currentInputConnection?.finishComposingText()
            clearEditorSession()
        } else {
            composingSpanReported = hasSpan
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        if (composing.isNotEmpty()) currentInputConnection?.finishComposingText()
        clearEditorSession()
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        activeEditor = false
        clearEditorSession()
        super.onFinishInput()
    }

    override fun onDestroy() {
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
            updateComposition(connection, composing + text)
        } else {
            if (composing.isNotEmpty() && lookupPending) {
                commitAfterLookup = PinyinCommit.KEEP_RAW
                deferredKeys.addLast { onText(text) }
                return
            }
            if (composing.isNotEmpty()) commitPinyin(connection, PinyinCommit.KEEP_RAW)
            connection.commitText(text, 1)
            collapseKnownSelection()
        }
        if (shift == ShiftState.ON) {
            shift = ShiftState.OFF
            render()
        }
    }

    override fun onSpace() {
        if (deferKey(::onSpace)) return
        val connection = activeConnection() ?: return
        if (composing.isNotEmpty()) {
            if (lookupPending) {
                commitAfterLookup = PinyinCommit.SPACE_AFTER_RAW
                return
            }
            commitPinyin(connection, PinyinCommit.SPACE_AFTER_RAW)
        } else {
            connection.commitText(" ", 1)
        }
        collapseKnownSelection()
    }

    override fun onDelete() {
        if (deferKey(::onDelete)) return
        val connection = activeConnection() ?: return
        if (composing.isNotEmpty()) {
            updateComposition(connection, composing.dropLast(1))
            return
        }

        if (selectionStart >= 0 && selectionEnd >= 0 && selectionStart != selectionEnd &&
            connection.commitText("", 1)
        ) {
            collapseKnownSelection()
            return
        }

        if (!profile.sensitive) {
            val before = connection.getTextBeforeCursor(MAX_DELETION_CONTEXT, 0)?.toString()
            if (!before.isNullOrEmpty()) {
                val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
                iterator.setText(before)
                val end = iterator.last()
                val previous = iterator.previous()
                if (previous != BreakIterator.DONE &&
                    connection.deleteSurroundingText(end - previous, 0)
                ) return
            }
        }
        if (!connection.deleteSurroundingTextInCodePoints(1, 0)) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
    }

    override fun onEnter() {
        if (deferKey(::onEnter)) return
        val connection = activeConnection() ?: return
        if (composing.isNotEmpty() && lookupPending) {
            commitAfterLookup = PinyinCommit.KEEP_RAW
            deferredKeys.addLast(::onEnter)
            return
        }
        if (composing.isNotEmpty()) commitPinyin(connection, PinyinCommit.KEEP_RAW)
        val action = profile.action
        if (action != null && connection.performEditorAction(action)) return
        if (profile.lineBreakAllowed) {
            connection.commitText("\n", 1)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    override fun onShift() {
        val now = SystemClock.elapsedRealtime()
        shift = when {
            shift == ShiftState.ON && now - lastShiftAt <= DOUBLE_TAP_INTERVAL_MS -> ShiftState.LOCKED
            shift != ShiftState.OFF -> ShiftState.OFF
            else -> ShiftState.ON
        }
        lastShiftAt = now
        render()
    }

    override fun onToggleSymbols() {
        if (deferKey(::onToggleSymbols)) return
        activeConnection()?.let(::finishComposition)
        symbols = !symbols
        shift = ShiftState.OFF
        render()
    }

    override fun onNextLanguage() {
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
        activeConnection()?.let(::finishComposition)
        preferences.setCurrentId(id)
        resetKeyboardState()
    }

    override fun onOpenSettings() {
        startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onSwitchSystemKeyboard() {
        getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }

    override fun onCandidate(candidate: String) {
        val connection = activeConnection() ?: return
        if (composing.isEmpty() || candidate !in candidates) return
        connection.commitText(candidate, 1)
        clearComposition()
        collapseKnownSelection()
    }

    private fun activeConnection(): InputConnection? {
        return currentInputConnection.takeIf { activeEditor }
    }

    private fun resetKeyboardState() {
        val enabled = enabledLayouts()
        val current = preferences.currentId()
        layout = enabled.firstOrNull { it.id == current } ?: enabled.first()
        shift = ShiftState.OFF
        symbols = false
        render()
    }

    private fun enabledLayouts() = preferences.enabledIds().mapNotNull { id ->
        LayoutCatalog.layouts.firstOrNull { it.id == id }
    }.ifEmpty { listOf(LayoutCatalog.layouts.first()) }

    private fun render() {
        keyboard?.showKeyboard(
            layout = layout,
            profile = profile,
            shift = shift,
            symbols = symbols,
            themeMode = preferences.themeMode(),
            haptics = preferences.hapticsEnabled(),
            keyHeightDp = preferences.keyHeightDp(),
            candidates = candidates,
        )
    }

    private fun updateComposition(connection: InputConnection, text: String) {
        if (!connection.setComposingText(text, 1)) {
            if (text.length > composing.length) connection.commitText(text.takeLast(1), 1)
            clearComposition()
            return
        }
        composing = text
        collapseKnownSelection()
        invalidateCandidates()
        if (text.isEmpty()) {
            connection.finishComposingText()
            return
        }
        val generation = candidateGeneration
        lookupPending = true
        candidateTask = candidateWorker.submit {
            val completed = try {
                pinyinEngine.candidates(text)
            } catch (_: java.io.IOException) {
                emptyList()
            }
            handler.post {
                if (activeEditor && generation == candidateGeneration && text == composing) {
                    lookupPending = false
                    candidates = completed
                    keyboard?.showCandidates(candidates)
                    commitAfterLookup?.let(::completeDeferredCommit)
                }
            }
        }
    }

    private fun finishComposition(connection: InputConnection) {
        if (composing.isEmpty()) return
        connection.finishComposingText()
        clearComposition()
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
        val raw = if (mode == PinyinCommit.SPACE_AFTER_RAW) "$composing " else composing
        connection.commitText(candidates.firstOrNull() ?: raw, 1)
        collapseKnownSelection()
        clearComposition()
    }

    private fun completeDeferredCommit(mode: PinyinCommit) {
        val connection = activeConnection()
        if (connection == null) {
            clearEditorSession()
            return
        }
        commitPinyin(connection, mode)
        while (commitAfterLookup == null && deferredKeys.isNotEmpty()) {
            deferredKeys.removeFirst().invoke()
        }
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
        const val MAX_DELETION_CONTEXT = 64
        const val DOUBLE_TAP_INTERVAL_MS = 350L
    }

    private enum class PinyinCommit { KEEP_RAW, SPACE_AFTER_RAW }
}

internal enum class ShiftState { OFF, ON, LOCKED }
