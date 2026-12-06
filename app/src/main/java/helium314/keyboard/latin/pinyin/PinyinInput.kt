// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.pinyin

import android.content.Context
import android.os.Handler
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import helium314.keyboard.event.Event
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.dictionary.Dictionary
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Editor-local Pinyin composition. All state and editor operations stay on the IME thread. */
class PinyinInput @JvmOverloads constructor(
    context: Context,
    private val connection: RichInputConnection,
    private val handler: Handler,
    private val showSuggestions: CandidateSink,
    private val worker: ExecutorService = Executors.newSingleThreadExecutor(),
) {
    fun interface CandidateSink {
        fun show(words: SuggestedWords)
    }

    private val engine = PinyinEngine(context)
    private var editor: InputConnection? = null
    private var editorRejectedComposition = false
    private var lookup: Future<*>? = null
    private var generation = 0
    private var raw = ""
    private var sawComposingSpan = false
    private var suggestions = SuggestedWords.getEmptyInstance()
    private var candidates = emptyList<String>()
    private var pendingCommit: CommitMode? = null
    private val deferredKeys = ArrayDeque<Runnable>()

    fun isComposing() = raw.isNotEmpty()
    fun isWaitingForCommit() = pendingCommit != null
    fun isAvailable() = !editorRejectedComposition

    fun onKey(event: Event, replay: Runnable): Boolean {
        discardStaleComposition()
        if (defer(replay)) return true
        if (!event.isDead && !event.isFunctionalKeyEvent && event.nextEvent == null) {
            return when (event.codePoint) {
                Constants.CODE_SPACE -> isComposing() && commitWhenReady(CommitMode.SPACE, null)
                Constants.CODE_ENTER -> {
                    finish()
                    false
                }
                else -> onText(event.textToCommit?.toString().orEmpty(), replay)
            }
        }
        if (event.keyCode == KeyCode.DELETE && event.metaState == 0 && isComposing()) {
            if (setText(raw.dropLast(1))) return true
            finish()
            return false
        }
        if (event.keyCode != KeyCode.SHIFT && event.keyCode != KeyCode.CAPS_LOCK) finish()
        return false
    }

    fun onText(text: String, replay: Runnable): Boolean {
        discardStaleComposition()
        if (defer(replay)) return true
        if (isPinyinKey(text)) {
            if (raw.length >= MAX_INPUT_LENGTH) finish()
            if (setText(raw + text)) return true
            finish()
            return false
        }
        return isComposing() && commitWhenReady(CommitMode.BEFORE_LITERAL, replay)
    }

    fun onSelection(
        oldStart: Int,
        oldEnd: Int,
        newStart: Int,
        newEnd: Int,
        spanStart: Int,
        spanEnd: Int,
    ): Boolean {
        discardStaleComposition()
        if (!isComposing()) return false
        val hasSpan = spanStart >= 0 && spanEnd >= spanStart
        if (hasSpan && newStart == newEnd && newEnd == spanEnd) {
            sawComposingSpan = true
            return true
        }
        // Some editors report the previous selection once before publishing the composing span.
        if (!hasSpan && !sawComposingSpan && connection.isBelatedExpectedUpdate(
                oldStart, newStart, oldEnd, newEnd, spanStart, spanEnd,
            )
        ) return true

        finish()
        connection.resetCachesUponCursorMoveAndReturnSuccess(newStart, newEnd, false)
        return true
    }

    fun pick(suggestion: SuggestedWordInfo?) {
        discardStaleComposition()
        if (suggestion == null || !isComposing() || suggestions.indexOf(suggestion) < 0) return
        edit { connection.commitText(suggestion.mWord, 1) }
        reset()
    }

    fun finish() {
        if (isComposing() && editor === connection.currentInputConnection) {
            edit { connection.finishComposingText() }
        }
        reset()
    }

    fun resetEditor() {
        reset()
        editorRejectedComposition = false
    }

    private fun reset() {
        if (!isComposing() && lookup == null && suggestions.isEmpty && pendingCommit == null
            && deferredKeys.isEmpty()) return
        raw = ""
        editor = null
        sawComposingSpan = false
        pendingCommit = null
        deferredKeys.clear()
        clearLookup()
    }

    fun close() {
        reset()
        worker.shutdownNow()
    }

    private fun isPinyinKey(text: String): Boolean {
        if (text.length != 1) return false
        val character = text.first().lowercaseChar()
        return character in 'a'..'z' || character == 'ü' ||
            (isComposing() && (character == '\'' || character == '’'))
    }

    private fun setText(text: String): Boolean {
        val currentEditor = connection.currentInputConnection ?: return false
        val starting = raw.isEmpty() && text.isNotEmpty()
        val changed = edit {
            if (!connection.trySetComposingText(text)) return@edit false
            if (text.isEmpty()) connection.finishComposingText()
            true
        }
        if (!changed) {
            editorRejectedComposition = true
            return false
        }
        raw = text
        editor = currentEditor.takeIf { text.isNotEmpty() }
        clearLookup()
        if (starting) showSuggestions.show(SuggestedWords.getEmptyInstance())
        if (!isComposing()) {
            sawComposingSpan = false
            return true
        }
        val request = generation
        lookup = worker.submit {
            val result = try {
                engine.candidates(text)
            } catch (_: IOException) {
                emptyList()
            }
            handler.post {
                if (request != generation) return@post
                if (currentEditor !== connection.currentInputConnection) {
                    reset()
                    return@post
                }
                lookup = null
                candidates = result
                val mode = pendingCommit
                if (mode == null) publishCandidates()
                else {
                    pendingCommit = null
                    commit(mode)
                    while (pendingCommit == null && deferredKeys.isNotEmpty()) {
                        if (currentEditor !== connection.currentInputConnection) {
                            resetEditor()
                            break
                        }
                        deferredKeys.removeFirst().run()
                    }
                }
            }
        }
        return true
    }

    private fun commitWhenReady(mode: CommitMode, after: Runnable?): Boolean {
        if (lookup != null) {
            pendingCommit = mode
            if (after != null) deferredKeys.addLast(after)
        } else {
            commit(mode)
            return after == null
        }
        return true
    }

    private fun commit(mode: CommitMode) {
        val text = candidates.firstOrNull() ?: if (mode == CommitMode.SPACE) "$raw " else raw
        edit { connection.commitText(text, 1) }
        raw = ""
        editor = null
        sawComposingSpan = false
        clearLookup()
    }

    private fun defer(replay: Runnable): Boolean {
        if (pendingCommit == null) return false
        deferredKeys.addLast(replay)
        return true
    }

    private fun discardStaleComposition() {
        if (editor != null && editor !== connection.currentInputConnection) resetEditor()
    }

    private fun clearLookup() {
        generation++
        lookup?.cancel(false)
        lookup = null
        candidates = emptyList()
        if (!suggestions.isEmpty) {
            suggestions = SuggestedWords.getEmptyInstance()
            showSuggestions.show(suggestions)
        }
    }

    private fun publishCandidates() {
        if (candidates.isEmpty()) return
        val typed = wordInfo(raw, SuggestedWordInfo.KIND_TYPED)
        // The typing strip shows ranked alternatives and the editor shows the raw composition.
        val ranked = arrayListOf(typed)
        candidates.mapTo(ranked) { wordInfo(it, SuggestedWordInfo.KIND_CORRECTION) }
        suggestions = SuggestedWords(ranked, null, typed, true, false, false,
            SuggestedWords.INPUT_STYLE_TYPING, SuggestedWords.NOT_A_SEQUENCE_NUMBER)
        showSuggestions.show(suggestions)
    }

    private inline fun <T> edit(action: () -> T): T {
        connection.beginBatchEdit()
        return try {
            action()
        } finally {
            connection.endBatchEdit()
        }
    }

    private enum class CommitMode { SPACE, BEFORE_LITERAL }

    companion object {
        private const val MAX_INPUT_LENGTH = 48
        const val SUBTYPE_MARKER = "Pinyin"
        @JvmField val SOURCE = Dictionary.PhonyDictionary("pinyin")

        private fun wordInfo(word: String, kind: Int) = SuggestedWordInfo(
            word, "", SuggestedWordInfo.MAX_SCORE, kind, SOURCE,
            SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE,
        )

        @JvmStatic
        fun supportsEditor(info: EditorInfo?): Boolean {
            if (info == null || info.imeOptions and EditorInfo.IME_FLAG_FORCE_ASCII != 0) return false
            val inputType = info.inputType
            if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
            return when (inputType and InputType.TYPE_MASK_VARIATION) {
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_URI,
                InputType.TYPE_TEXT_VARIATION_FILTER,
                InputType.TYPE_TEXT_VARIATION_PHONETIC -> false
                else -> true
            }
        }
    }
}
