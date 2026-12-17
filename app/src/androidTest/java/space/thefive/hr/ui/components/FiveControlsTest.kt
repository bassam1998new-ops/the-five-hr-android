package space.thefive.hr.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FiveControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun primaryActionInvokesCallback() {
        val clicks = mutableStateOf(0)
        compose.setContent {
            MaterialTheme {
                FivePrimaryButton(label = "Continue", onClick = { clicks.value++ })
            }
        }
        compose.onNodeWithText("Continue").performClick()
        compose.runOnIdle { assertEquals(1, clicks.value) }
    }

    @Test fun disabledActionExplainsWhyAndFieldErrorStaysVisible() {
        compose.setContent {
            MaterialTheme {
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
