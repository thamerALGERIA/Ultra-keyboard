package io.github.thameralgeria.ultrakeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class ShiftControllerTest {
    @Test
    fun aTapCanOverrideAutomaticCapitalizationForOneKey() {
        val shift = ShiftController().apply { automatic = true }
        assertEquals(ShiftState.ON, shift.state)
        shift.tap(0)
        assertEquals(ShiftState.OFF, shift.state)
        shift.consume()
        assertEquals(ShiftState.ON, shift.state)
    }

    @Test
    fun doubleTapLocksFromBothInitialStates() {
        for (automatic in listOf(false, true)) {
            val shift = ShiftController().apply { this.automatic = automatic }
            shift.tap(0)
            shift.tap(250)
            assertEquals(ShiftState.LOCKED, shift.state)
            shift.consume()
            assertEquals(ShiftState.LOCKED, shift.state)
            shift.tap(260)
            assertEquals(ShiftState.OFF, shift.state)
            shift.tap(270)
            assertEquals(ShiftState.ON, shift.state)
            shift.reset()
            assertEquals(ShiftState.OFF, shift.state)
        }
    }

    @Test
    fun typingAndSlowTapsBreakTheCapsLockGesture() {
        val shift = ShiftController()
        shift.tap(0)
        shift.consume()
        shift.tap(100)
        assertEquals(ShiftState.ON, shift.state)
        shift.tap(500)
        assertEquals(ShiftState.OFF, shift.state)
    }
}
