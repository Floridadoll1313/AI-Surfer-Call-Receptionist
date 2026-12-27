package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.ui.components.CompactNumericKeypad
import com.example.ui.components.NumberPadToggleIconButton
import com.example.ui.components.NumericKeypadMode
import com.example.ui.theme.OceanPalette
import com.example.ui.theme.ThemeProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NumericKeypadTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun compactNumericKeypad_togglesOpenEntersPhoneDigitsAndDeletesCleanly() {
    var latestValue = ""
    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        var visible by remember { mutableStateOf(false) }
        var value by remember { mutableStateOf("") }
        Column {
          NumberPadToggleIconButton(
            isOpen = visible,
            onToggle = { visible = !visible },
            tag = "test_numpad_toggle"
          )
          CompactNumericKeypad(
            visible = visible,
            mode = NumericKeypadMode.PHONE,
            currentValue = value,
            onValueChange = {
              value = it
              latestValue = it
            },
            onDismiss = { visible = false },
            tagPrefix = "test_phone"
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("test_phone_keypad").assertDoesNotExist()
    composeTestRule.onNodeWithTag("test_numpad_toggle").performClick()
    composeTestRule.onNodeWithTag("test_phone_keypad").assertIsDisplayed()

    composeTestRule.onNodeWithTag("test_phone_key_+").performClick()
    composeTestRule.onNodeWithTag("test_phone_key_1").performClick()
    composeTestRule.onNodeWithTag("test_phone_key_8").performClick()
    composeTestRule.onNodeWithTag("test_phone_key_0").performClick()
    composeTestRule.onNodeWithTag("test_phone_key_8").performClick()
    assertEquals("+1808", latestValue)

    composeTestRule.onNodeWithTag("test_phone_key_del").performClick()
    assertEquals("+180", latestValue)

    composeTestRule.onNodeWithTag("test_phone_keypad_done").performClick()
    composeTestRule.onNodeWithTag("test_phone_keypad").assertDoesNotExist()
  }
}
