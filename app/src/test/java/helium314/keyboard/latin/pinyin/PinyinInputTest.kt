// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.pinyin

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import helium314.keyboard.event.Event
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.SuggestedWords
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class PinyinInputTest {
    private val connection = Mockito.mock(RichInputConnection::class.java).apply {
        Mockito.`when`(currentInputConnection).thenReturn(Mockito.mock(InputConnection::class.java))
        Mockito.`when`(trySetComposingText(Mockito.anyString())).thenReturn(true)
    }
    private val worker = Executors.newSingleThreadExecutor()
    private val shown = mutableListOf<SuggestedWords>()
    private val input = PinyinInput(RuntimeEnvironment.getApplication(), connection,
        Handler(Looper.getMainLooper()), { words -> shown += words }, worker)

    @After
    fun close() = input.close()

    @Test
    fun spaceConvertsBestCandidateAndPreservesUnknownPinyin() {
        type("nihao")
        press(' '.code)
        waitForCandidates()
        Mockito.verify(connection).commitText("你好", 1)
        assertFalse(input.isComposing())

        type("zzzz")
        press(' '.code)
        waitForCandidates()
        Mockito.verify(connection).commitText("zzzz ", 1)
    }

    @Test
    fun choosingCandidateReplacesTheComposingSpan() {
        type("nihao")
        waitForCandidates()
        val words = shown.last()
        assertEquals("nihao", words.getWord(0))
        assertEquals("你好", words.getWord(1))
        val selected = words.getInfo(2)
        input.pick(selected)
        Mockito.verify(connection).commitText(selected.mWord, 1)
        assertTrue(shown.last().isEmpty)
        assertFalse(input.isComposing())
    }

    @Test
    fun backspaceEditsOnlyTheCurrentPinyinAndThenFallsBackToTheEditor() {
        type("ni")
        press(KeyCode.DELETE)
        Mockito.verify(connection, Mockito.times(2)).trySetComposingText("n")
        press(KeyCode.DELETE)
        Mockito.verify(connection).trySetComposingText("")
        Mockito.verify(connection).finishComposingText()
        assertFalse(input.onKey(key(KeyCode.DELETE)) {})
    }

    @Test
    fun queuedSpaceCannotCommitToAnotherEditor() {
        type("nihao")
        press(' '.code)
        Mockito.`when`(connection.currentInputConnection).thenReturn(Mockito.mock(InputConnection::class.java))
        waitForCandidates()
        Mockito.verify(connection, Mockito.never()).commitText(Mockito.anyString(), Mockito.anyInt())
        assertFalse(input.isComposing())
    }

    @Test
    fun sensitiveAndDirectInputFieldsBypassComposition() {
        val normalText = InputType.TYPE_CLASS_TEXT
        fun supports(type: Int, options: Int = 0) = PinyinInput.supportsEditor(EditorInfo().apply {
            inputType = type
            imeOptions = options
        })
        assertTrue(supports(normalText))
        assertTrue(supports(normalText, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
        assertFalse(supports(normalText, EditorInfo.IME_FLAG_FORCE_ASCII))
        assertFalse(supports(normalText or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertFalse(supports(normalText or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertFalse(supports(normalText or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertFalse(supports(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
    }

    private fun type(text: String) = text.forEach { press(it.code) }

    private fun press(code: Int) {
        assertTrue(input.onKey(key(code)) { error("Unexpected deferred key") })
    }

    private fun key(code: Int) = Event.createSoftwareKeypressEvent(code, 0, 0, 0, false)

    private fun waitForCandidates() {
        worker.submit {}.get(5, TimeUnit.SECONDS)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }
}
