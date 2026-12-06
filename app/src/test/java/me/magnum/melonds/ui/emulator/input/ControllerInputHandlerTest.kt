package me.magnum.melonds.ui.emulator.input

import android.view.KeyEvent
import android.view.MotionEvent
import me.magnum.melonds.domain.model.ControllerConfiguration
import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.domain.model.InputConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerInputHandlerTest {

    private companion object {
        const val DEVICE_ID = 1
        val SELECT = ControllerInputHandler.Control.Key(KeyEvent.KEYCODE_BUTTON_SELECT)
        val START = ControllerInputHandler.Control.Key(KeyEvent.KEYCODE_BUTTON_START)
        val BUTTON_A = ControllerInputHandler.Control.Key(KeyEvent.KEYCODE_BUTTON_A)
        val BUTTON_B = ControllerInputHandler.Control.Key(KeyEvent.KEYCODE_BUTTON_B)
        val BUTTON_R1 = ControllerInputHandler.Control.Key(KeyEvent.KEYCODE_BUTTON_R1)
        val UNBOUND = ControllerInputHandler.Control.Key(KeyEvent.KEYCODE_BUTTON_THUMBL)
        val RIGHT_TRIGGER = ControllerInputHandler.Control.Axis(MotionEvent.AXIS_RTRIGGER, InputConfig.Assignment.Axis.Direction.POSITIVE)
        val STICK_LEFT = ControllerInputHandler.Control.Axis(MotionEvent.AXIS_X, InputConfig.Assignment.Axis.Direction.NEGATIVE)
    }

    private val events = mutableListOf<String>()

    private fun createHandler(vararg configs: InputConfig): ControllerInputHandler {
        return ControllerInputHandler(
            controllerConfiguration = ControllerConfiguration(configs.toList()),
            onInputPressed = { events.add("press $it") },
            onInputReleased = { events.add("release $it") },
        )
    }

    private fun defaultHandler(): ControllerInputHandler {
        return createHandler(
            InputConfig(Input.SELECT, InputConfig.Assignment.Key(null, KeyEvent.KEYCODE_BUTTON_SELECT)),
            InputConfig(Input.START, InputConfig.Assignment.Key(null, KeyEvent.KEYCODE_BUTTON_START)),
            InputConfig(Input.B, InputConfig.Assignment.Key(null, KeyEvent.KEYCODE_BUTTON_A)),
            InputConfig(Input.A, InputConfig.Assignment.Key(null, KeyEvent.KEYCODE_BUTTON_B)),
            InputConfig(Input.LEFT, InputConfig.Assignment.Axis(null, MotionEvent.AXIS_X, InputConfig.Assignment.Axis.Direction.NEGATIVE)),
            InputConfig(Input.PAUSE, InputConfig.Assignment.Key(null, KeyEvent.KEYCODE_BUTTON_A, listOf(KeyEvent.KEYCODE_BUTTON_SELECT))),
            InputConfig(Input.QUICK_SAVE, InputConfig.Assignment.Key(null, KeyEvent.KEYCODE_BUTTON_R1, listOf(KeyEvent.KEYCODE_BUTTON_SELECT))),
            InputConfig(Input.RESET, InputConfig.Assignment.Key(null, KeyEvent.KEYCODE_BUTTON_R1, listOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START))),
        )
    }

    @Test
    fun singleKeyIsDispatchedAsRegularInput() {
        val handler = defaultHandler()

        assertTrue(handler.onControlPressed(DEVICE_ID, BUTTON_B))
        assertTrue(handler.onControlReleased(DEVICE_ID, BUTTON_B))

        assertEquals(listOf("press A", "release A"), events)
    }

    @Test
    fun axisIsDispatchedAsRegularInput() {
        val handler = defaultHandler()

        assertTrue(handler.onControlPressed(DEVICE_ID, STICK_LEFT))
        assertTrue(handler.onControlReleased(DEVICE_ID, STICK_LEFT))

        assertEquals(listOf("press LEFT", "release LEFT"), events)
    }

    @Test
    fun modifierAloneIsDispatchedAsRegularInput() {
        val handler = defaultHandler()

        handler.onControlPressed(DEVICE_ID, SELECT)
        handler.onControlReleased(DEVICE_ID, SELECT)

        assertEquals(listOf("press SELECT", "release SELECT"), events)
    }

    @Test
    fun combinationKeyWithoutModifierIsDispatchedAsRegularInput() {
        val handler = defaultHandler()

        handler.onControlPressed(DEVICE_ID, BUTTON_A)
        handler.onControlReleased(DEVICE_ID, BUTTON_A)

        assertEquals(listOf("press B", "release B"), events)
    }

    @Test
    fun combinationReleasesModifierAndDoesNotDispatchMainKey() {
        val handler = defaultHandler()

        handler.onControlPressed(DEVICE_ID, SELECT)
        handler.onControlPressed(DEVICE_ID, BUTTON_A)
        handler.onControlReleased(DEVICE_ID, BUTTON_A)
        handler.onControlReleased(DEVICE_ID, SELECT)

        assertEquals(listOf("press SELECT", "release SELECT", "press PAUSE", "release PAUSE"), events)
    }

    @Test
    fun releasingModifierFirstEndsCombinationWithoutLeavingInputsPressed() {
        val handler = defaultHandler()

        handler.onControlPressed(DEVICE_ID, SELECT)
        handler.onControlPressed(DEVICE_ID, BUTTON_A)
        handler.onControlReleased(DEVICE_ID, SELECT)
        handler.onControlReleased(DEVICE_ID, BUTTON_A)

        assertEquals(listOf("press SELECT", "release SELECT", "press PAUSE", "release PAUSE"), events)
    }

    @Test
    fun combinationIsNotTriggeredWhenModifierIsPressedLast() {
        val handler = defaultHandler()

        handler.onControlPressed(DEVICE_ID, BUTTON_A)
        handler.onControlPressed(DEVICE_ID, SELECT)
        handler.onControlReleased(DEVICE_ID, SELECT)
        handler.onControlReleased(DEVICE_ID, BUTTON_A)

        assertEquals(listOf("press B", "press SELECT", "release SELECT", "release B"), events)
    }

    @Test
    fun combinationCanBeRepeatedWhileModifierIsHeld() {
        val handler = defaultHandler()

        handler.onControlPressed(DEVICE_ID, SELECT)
        handler.onControlPressed(DEVICE_ID, BUTTON_R1)
        handler.onControlReleased(DEVICE_ID, BUTTON_R1)
        handler.onControlPressed(DEVICE_ID, BUTTON_R1)
        handler.onControlReleased(DEVICE_ID, BUTTON_R1)
        handler.onControlReleased(DEVICE_ID, SELECT)

        assertEquals(listOf("press SELECT", "release SELECT", "press QUICK_SAVE", "release QUICK_SAVE", "press QUICK_SAVE", "release QUICK_SAVE"), events)
    }

    @Test
    fun combinationWithMoreModifiersTakesPrecedence() {
        val handler = defaultHandler()

        handler.onControlPressed(DEVICE_ID, SELECT)
        handler.onControlPressed(DEVICE_ID, START)
        handler.onControlPressed(DEVICE_ID, BUTTON_R1)

        assertEquals(listOf("press SELECT", "press START", "release SELECT", "release START", "press RESET"), events)
    }

    @Test
    fun otherKeysAreDispatchedWhileModifierIsHeld() {
        val handler = defaultHandler()

        handler.onControlPressed(DEVICE_ID, SELECT)
        handler.onControlPressed(DEVICE_ID, BUTTON_B)
        handler.onControlReleased(DEVICE_ID, BUTTON_B)
        handler.onControlReleased(DEVICE_ID, SELECT)

        assertEquals(listOf("press SELECT", "press A", "release A", "release SELECT"), events)
    }

    @Test
    fun combinationsAreTrackedPerDevice() {
        val handler = defaultHandler()

        handler.onControlPressed(DEVICE_ID, SELECT)
        handler.onControlPressed(DEVICE_ID + 1, BUTTON_A)
        handler.onControlReleased(DEVICE_ID + 1, BUTTON_A)
        handler.onControlReleased(DEVICE_ID, SELECT)

        assertEquals(listOf("press SELECT", "press B", "release B", "release SELECT"), events)
    }

    @Test
    fun modifierOnlyKeyIsConsumedButNotDispatched() {
        val handler = createHandler(
            InputConfig(Input.PAUSE, InputConfig.Assignment.Key(null, KeyEvent.KEYCODE_BUTTON_A, listOf(KeyEvent.KEYCODE_BUTTON_SELECT))),
        )

        assertTrue(handler.onControlPressed(DEVICE_ID, SELECT))
        assertTrue(handler.onControlReleased(DEVICE_ID, SELECT))
        assertTrue(events.isEmpty())
    }

    @Test
    fun unboundKeyIsNotConsumed() {
        val handler = defaultHandler()

        assertFalse(handler.onControlPressed(DEVICE_ID, UNBOUND))
        assertFalse(handler.onControlReleased(DEVICE_ID, UNBOUND))
        assertTrue(events.isEmpty())
    }

    @Test
    fun releaseAllInputsReleasesHeldInputsAndForgetsModifiers() {
        val handler = defaultHandler()

        handler.onControlPressed(DEVICE_ID, SELECT)
        handler.onControlPressed(DEVICE_ID, BUTTON_R1)
        handler.releaseAllInputs()
        // Select was released while the emulator did not have focus. Pressing A must not trigger the combination
        handler.onControlPressed(DEVICE_ID, BUTTON_A)

        assertEquals(listOf("press SELECT", "release SELECT", "press QUICK_SAVE", "release QUICK_SAVE", "press B"), events)
    }

    @Test
    fun axisCanBeUsedAsMainControlOfCombination() {
        val handler = createHandler(
            InputConfig(Input.SELECT, InputConfig.Assignment.Key(null, KeyEvent.KEYCODE_BUTTON_SELECT)),
            InputConfig(Input.FAST_FORWARD, InputConfig.Assignment.Axis(null, MotionEvent.AXIS_RTRIGGER, InputConfig.Assignment.Axis.Direction.POSITIVE, listOf(KeyEvent.KEYCODE_BUTTON_SELECT))),
        )

        // Without the modifier, the trigger does nothing
        assertTrue(handler.onControlPressed(DEVICE_ID, RIGHT_TRIGGER))
        assertTrue(handler.onControlReleased(DEVICE_ID, RIGHT_TRIGGER))
        handler.onControlPressed(DEVICE_ID, SELECT)
        handler.onControlPressed(DEVICE_ID, RIGHT_TRIGGER)
        handler.onControlReleased(DEVICE_ID, RIGHT_TRIGGER)
        handler.onControlReleased(DEVICE_ID, SELECT)

        assertEquals(listOf("press SELECT", "release SELECT", "press FAST_FORWARD", "release FAST_FORWARD"), events)
    }
}
