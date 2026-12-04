package io.github.thameralgeria.ultrakeyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorProfileTest {
    @Test
    fun passwordAndPinBypassPinyin() {
        val password = EditorProfile.from(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            EditorInfo.IME_ACTION_DONE,
        )
        val pin = EditorProfile.from(
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            EditorInfo.IME_ACTION_DONE,
        )

        assertTrue(password.sensitive)
        assertFalse(password.compositionAllowed)
        assertTrue(pin.sensitive)
        assertTrue(pin.numberPad)
        assertFalse(pin.compositionAllowed)
        assertFalse(pin.decimal)
    }

    @Test
    fun multilineEditorOverridesEnterActionWhenRequested() {
        val profile = EditorProfile.from(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION,
        )

        assertNull(profile.action)
        assertTrue(profile.lineBreakAllowed)
        assertTrue(profile.compositionAllowed)
    }

    @Test
    fun capitalizationFlagsApplyOnlyToEligibleTextFields() {
        val capModes = InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        val text = EditorProfile.from(InputType.TYPE_CLASS_TEXT or capModes, 0)
        val url = EditorProfile.from(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or capModes, 0)
        val password = EditorProfile.from(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or capModes,
            0,
        )

        assertEquals(capModes, text.capitalizationModes)
        assertEquals(0, url.capitalizationModes)
        assertFalse(url.compositionAllowed)
        assertEquals(0, password.capitalizationModes)
        assertFalse(password.compositionAllowed)
    }

    @Test
    fun defaultActionAndCustomActionArePreserved() {
        val search = EditorProfile.from(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH)
        val custom = EditorProfile.from(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_DONE, 47, "Find")

        assertEquals(EditorInfo.IME_ACTION_SEARCH, search.action)
        assertEquals(47, custom.action)
        assertEquals("Find", custom.actionLabel)
    }
}
