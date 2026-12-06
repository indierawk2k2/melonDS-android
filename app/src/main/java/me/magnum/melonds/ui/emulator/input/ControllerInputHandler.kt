package me.magnum.melonds.ui.emulator.input

import me.magnum.melonds.domain.model.ControllerConfiguration
import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.domain.model.InputConfig

/**
 * Translates presses and releases of controller controls (keys and axis directions) into [Input] presses and releases, taking
 * key combinations into account.
 *
 * A combination is triggered when its main control is pressed while all of its modifier keys are already held. Modifier keys
 * keep working as regular inputs on their own: they are dispatched as soon as they are pressed, and released once a
 * combination that uses them is triggered, so that the emulated system does not see them held during the combination. The
 * main control of a triggered combination is never dispatched as a regular input.
 */
class ControllerInputHandler(
    controllerConfiguration: ControllerConfiguration,
    private val onInputPressed: (Input) -> Unit,
    private val onInputReleased: (Input) -> Unit,
) {

    sealed class Control {
        data class Key(val keyCode: Int) : Control()
        data class Axis(val axisCode: Int, val direction: InputConfig.Assignment.Axis.Direction) : Control()
    }

    private data class Binding(
        val input: Input,
        val deviceId: Int?,
        val control: Control,
        val modifierKeyCodes: List<Int>,
    ) {
        fun matches(deviceId: Int, control: Control): Boolean {
            return (this.deviceId == null || this.deviceId == deviceId) && this.control == control
        }

        fun usesModifier(deviceId: Int, keyCode: Int): Boolean {
            return (this.deviceId == null || this.deviceId == deviceId) && modifierKeyCodes.contains(keyCode)
        }
    }

    private data class DeviceControl(val deviceId: Int, val control: Control)

    private val singleBindings: List<Binding>
    private val combinationBindings: List<Binding>

    private val pressedControls = mutableSetOf<DeviceControl>()
    private val pressedSingleInputs = mutableMapOf<DeviceControl, Input>()
    private val activeCombinations = mutableMapOf<DeviceControl, Binding>()
    private val consumedControls = mutableSetOf<DeviceControl>()

    init {
        val bindings = controllerConfiguration.inputMapper.flatMap { inputConfig ->
            listOf(inputConfig.assignment, inputConfig.altAssignment).mapNotNull { assignment ->
                when (assignment) {
                    is InputConfig.Assignment.Key -> Binding(inputConfig.input, assignment.deviceId, Control.Key(assignment.keyCode), assignment.modifierKeyCodes)
                    is InputConfig.Assignment.Axis -> Binding(inputConfig.input, assignment.deviceId, Control.Axis(assignment.axisCode, assignment.direction), assignment.modifierKeyCodes)
                    InputConfig.Assignment.None -> null
                }
            }
        }

        singleBindings = bindings.filter { it.modifierKeyCodes.isEmpty() }
        // Combinations with more modifiers take precedence over combinations with fewer modifiers
        combinationBindings = bindings.filter { it.modifierKeyCodes.isNotEmpty() }.sortedByDescending { it.modifierKeyCodes.size }
    }

    /**
     * Handles the press of the given control.
     *
     * @return True if the control is used by any binding, false otherwise
     */
    fun onControlPressed(deviceId: Int, control: Control): Boolean {
        val deviceControl = DeviceControl(deviceId, control)
        if (!pressedControls.add(deviceControl)) {
            return isControlBound(deviceId, control)
        }

        val combination = combinationBindings.firstOrNull { binding ->
            binding.matches(deviceId, control) && binding.modifierKeyCodes.all { pressedControls.contains(DeviceControl(deviceId, Control.Key(it))) }
        }

        if (combination != null) {
            combination.modifierKeyCodes.forEach { modifierKeyCode ->
                val modifierControl = DeviceControl(deviceId, Control.Key(modifierKeyCode))
                pressedSingleInputs.remove(modifierControl)?.let(onInputReleased)
                consumedControls.add(modifierControl)
            }
            consumedControls.add(deviceControl)
            activeCombinations[deviceControl] = combination
            onInputPressed(combination.input)
            return true
        }

        val singleInput = singleBindings.firstOrNull { it.matches(deviceId, control) }?.input
        if (singleInput != null) {
            pressedSingleInputs[deviceControl] = singleInput
            onInputPressed(singleInput)
            return true
        }

        return isControlBound(deviceId, control)
    }

    /**
     * Handles the release of the given control.
     *
     * @return True if the control is used by any binding, false otherwise
     */
    fun onControlReleased(deviceId: Int, control: Control): Boolean {
        val deviceControl = DeviceControl(deviceId, control)
        if (pressedControls.remove(deviceControl)) {
            activeCombinations.remove(deviceControl)?.let { onInputReleased(it.input) }

            if (control is Control.Key) {
                // Releasing a modifier also ends any active combination that depends on it
                val dependentCombinations = activeCombinations.filter { (combinationControl, binding) ->
                    combinationControl.deviceId == deviceId && binding.modifierKeyCodes.contains(control.keyCode)
                }
                dependentCombinations.forEach { (combinationControl, binding) ->
                    activeCombinations.remove(combinationControl)
                    onInputReleased(binding.input)
                }
            }

            consumedControls.remove(deviceControl)
            pressedSingleInputs.remove(deviceControl)?.let(onInputReleased)
        }

        return isControlBound(deviceId, control)
    }

    /**
     * Releases all inputs that are currently pressed and forgets the state of all controls. Should be called when the
     * controller events stop being delivered (for example, when a dialog takes focus), since release events will be lost.
     */
    fun releaseAllInputs() {
        val inputsToRelease = pressedSingleInputs.values + activeCombinations.values.map { it.input }
        pressedControls.clear()
        pressedSingleInputs.clear()
        activeCombinations.clear()
        consumedControls.clear()
        inputsToRelease.forEach(onInputReleased)
    }

    fun isControlBound(deviceId: Int, control: Control): Boolean {
        return singleBindings.any { it.matches(deviceId, control) } || combinationBindings.any {
            it.matches(deviceId, control) || (control is Control.Key && it.usesModifier(deviceId, control.keyCode))
        }
    }
}
