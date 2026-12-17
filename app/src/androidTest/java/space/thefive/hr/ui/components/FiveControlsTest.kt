package space.thefive.hr.ui.components

import space.thefive.hr.foundation.R
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.testText
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import space.thefive.hr.ui.setReadyContent
import org.junit.Rule
import org.junit.Test

class FiveControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun primaryActionInvokesCallback() {
        val clicks = mutableStateOf(0)
        compose.setReadyContent {
            TestLocaleTheme {
                FivePrimaryButton(label = "Continue", onClick = { clicks.value++ })
            }
        }
        compose.onNodeWithText("Continue").performClick()
        compose.runOnIdle { assertEquals(1, clicks.value) }
    }

    @Test fun busyButtonExposesFeedbackAndCannotRepeatAction() {
        val clicks = mutableStateOf(0)
        compose.setReadyContent {
            TestLocaleTheme {
                FiveSecondaryButton("Save", { clicks.value++ }, status = ButtonFeedbackStatus.Busy, tinted = true)
            }
        }
        compose.onNodeWithText("Save").assertIsNotEnabled().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, testText(R.string.foundation_button_busy)))
        compose.runOnIdle { assertEquals(0, clicks.value) }
    }

    @Test fun disabledActionExplainsWhyAndFieldErrorStaysVisible() {
        compose.setReadyContent {
            TestLocaleTheme {
                FiveCard {
                    FiveSecondaryButton(label = "Save", onClick = {}, enabled = false,
                        disabledReason = "Complete the required field")
                    FiveField(label = "Name", value = "", onValueChange = {},
                        error = "Name is required")
                }
            }
        }
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Complete the required field").assertIsDisplayed()
        compose.onNodeWithText("Name is required").assertIsDisplayed()
    }
}
