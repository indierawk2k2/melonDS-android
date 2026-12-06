package me.magnum.melonds.impl.dtos.input

import kotlinx.serialization.json.Json
import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.domain.model.InputConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class ControllerConfigurationDtoSerializationTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Test
    fun readsKeyAndAxisChords() {
        val dto = json.decodeFromString<ControllerConfigurationDto>(
            """
            {
              "inputMapper": [
                {"input": "EXIT_GAME", "assignment": {"type": "chord", "deviceId": null, "keyCode": 96, "modifierKeyCode": 109}},
                {"input": "FAST_FORWARD", "assignment": {"type": "chord", "deviceId": null, "keyCode": 105, "modifierKeyCode": 109},
                 "altAssignment": {"type": "chord", "deviceId": null, "axisCode": 22, "direction": "POSITIVE", "modifierKeyCode": 109}},
                {"input": "TOGGLE_FPS_COUNTER", "assignment": {"type": "chord", "deviceId": null, "keyCode": 99, "modifierKeyCode": 109}}
              ]
            }
            """.trimIndent()
        )

        val configuration = dto.toControllerConfiguration()
        val exit = configuration.inputMapper.first { it.input == Input.EXIT_GAME }
        val fastForward = configuration.inputMapper.first { it.input == Input.FAST_FORWARD }
        val fps = configuration.inputMapper.first { it.input == Input.TOGGLE_FPS_COUNTER }

        assertEquals(InputConfig.Assignment.Key(null, 96, 109), exit.assignment)
        assertEquals(InputConfig.Assignment.Key(null, 105, 109), fastForward.assignment)
        assertEquals(InputConfig.Assignment.Axis(null, 22, InputConfig.Assignment.Axis.Direction.POSITIVE, 109), fastForward.altAssignment)
        assertEquals(InputConfig.Assignment.Key(null, 99, 109), fps.assignment)
    }

    @Test
    fun roundTripsAxisChord() {
        val original = InputConfigDto.fromInputConfig(
            InputConfig(
                input = Input.HOLD_FAST_FORWARD,
                assignment = InputConfig.Assignment.Axis(null, 22, InputConfig.Assignment.Axis.Direction.POSITIVE, 109),
            )
        )

        val encoded = json.encodeToString(InputConfigDto.serializer(), original)
        val decoded = json.decodeFromString(InputConfigDto.serializer(), encoded).toInputConfig()

        assertEquals(original.toInputConfig(), decoded)
    }
}
