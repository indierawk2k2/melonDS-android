package me.magnum.melonds.ui.emulator.input

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import me.magnum.melonds.domain.model.ControllerConfiguration
import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.domain.model.InputConfig
import kotlin.math.absoluteValue

class InputProcessor(controllerConfiguration: ControllerConfiguration, private val systemInputListener: IInputListener, private val frontendInputListener: IInputListener) : INativeInputListener {

    private val axisStates: Map<Axis, AxisState>
    private val controllerInputHandler = ControllerInputHandler(
        controllerConfiguration = controllerConfiguration,
        onInputPressed = ::dispatchInputPressed,
        onInputReleased = ::dispatchInputReleased,
    )

    init {
        val axis = controllerConfiguration.inputMapper.flatMap { inputConfig ->
            listOf(inputConfig.assignment, inputConfig.altAssignment)
        }.mapNotNull { assignment ->
            (assignment as? InputConfig.Assignment.Axis)?.let {
                Axis(it.deviceId, it.axisCode, it.direction)
            }
        }

        axisStates = axis.associateWith { AxisState(0f, false) }
    }

    override fun onKeyEvent(keyEvent: KeyEvent): Boolean {
        val control = ControllerInputHandler.Control.Key(keyEvent.keyCode)
        return when (keyEvent.action) {
            KeyEvent.ACTION_DOWN -> {
                if (keyEvent.repeatCount > 0) {
                    controllerInputHandler.isControlBound(keyEvent.deviceId, control)
                } else {
                    controllerInputHandler.onControlPressed(keyEvent.deviceId, control)
                }
            }
            KeyEvent.ACTION_UP -> controllerInputHandler.onControlReleased(keyEvent.deviceId, control)
            else -> false
        }
    }

    override fun onMotionEvent(motionEvent: MotionEvent): Boolean {
        if (motionEvent.isFromSource(InputDevice.SOURCE_CLASS_JOYSTICK)) {
            val deviceAxis = axisStates.filterKeys { it.deviceId == null || it.deviceId == motionEvent.deviceId }
            deviceAxis.forEach {
                val axis = it.key
                val axisState = it.value

                val newValue = motionEvent.getAxisValue(axis.axisCode)
                val clampedValue = when (axis.direction) {
                    InputConfig.Assignment.Axis.Direction.POSITIVE -> newValue.coerceAtLeast(0f)
                    InputConfig.Assignment.Axis.Direction.NEGATIVE -> newValue.coerceAtMost(0f)
                }

                if (axisState.shouldToggleFor(newValue = clampedValue)) {
                    val control = ControllerInputHandler.Control.Axis(axis.axisCode, axis.direction)
                    if (axisState.active) {
                        axisState.active = false
                        controllerInputHandler.onControlReleased(motionEvent.deviceId, control)
                    } else {
                        axisState.active = true
                        controllerInputHandler.onControlPressed(motionEvent.deviceId, control)
                    }
                }
                axisState.value = clampedValue
            }
            return deviceAxis.isNotEmpty()
        } else {
            return false
        }
    }

    override fun releaseAllInputs() {
        axisStates.values.forEach {
            it.value = 0f
            it.active = false
        }
        controllerInputHandler.releaseAllInputs()
    }

    private fun dispatchInputPressed(input: Input) {
        if (input.isSystemInput) {
            systemInputListener.onKeyPress(input)
        } else {
            frontendInputListener.onKeyPress(input)
        }
    }

    private fun dispatchInputReleased(input: Input) {
        if (input.isSystemInput) {
            systemInputListener.onKeyReleased(input)
        } else {
            frontendInputListener.onKeyReleased(input)
        }
    }

    private data class Axis(
        val deviceId: Int?,
        val axisCode: Int,
        val direction: InputConfig.Assignment.Axis.Direction,
    )

    private data class AxisState(
        var value: Float,
        var active: Boolean,
    ) {
        fun shouldToggleFor(newValue: Float): Boolean {
            return if (active) {
                newValue.absoluteValue < 0.5f
            } else {
                newValue.absoluteValue >= 0.5f
            }
        }
    }
}