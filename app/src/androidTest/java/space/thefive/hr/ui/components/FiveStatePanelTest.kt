package space.thefive.hr.ui.components

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import space.thefive.hr.ui.setReadyContent
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.testText
import space.thefive.hr.ui.theme.TheFiveHrTheme

class FiveStatePanelTest {
    @get:Rule val compose = createComposeRule()

    @Test fun statesKeepRowsOnlyWhenReadyOrPartial() {
        val state = mutableStateOf(StatePanelState.Ready)
        val retries = mutableStateOf(0)
        compose.setReadyContent {
            TestLocaleTheme {
                TheFiveHrTheme(reduceMotionOverride = true) {
                    FiveHrStatePanel(state.value, onRetry = { retries.value++ }) {
                        androidx.compose.material3.Text("Loaded fixture")
                    }
                }
            }
        }
        compose.onNodeWithText("Loaded fixture").assertIsDisplayed()
        compose.runOnIdle { state.value = StatePanelState.Partial }
        compose.onNodeWithText("Loaded fixture").assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.review_partial_message)).assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.preview_retry)).performClick()
        compose.runOnIdle { assertEquals(1, retries.value); state.value = StatePanelState.Loading }
        compose.onNodeWithText(testText(R.string.preview_loading)).assertIsDisplayed()
        compose.onNodeWithText("Loaded fixture").assertDoesNotExist()
        compose.runOnIdle { state.value = StatePanelState.Zero }
        compose.onNodeWithText(testText(R.string.review_zero_message)).assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.preview_retry)).assertDoesNotExist()
        compose.runOnIdle { state.value = StatePanelState.Error }
        compose.onNodeWithText(testText(R.string.preview_load_failed)).assertIsDisplayed()
        compose.onNodeWithText("Loaded fixture").assertDoesNotExist()
    }

    @Test fun contextualEmptyActionAndDeniedGrantors() {
        val state = mutableStateOf(StatePanelState.Empty)
        val grantors = mutableStateOf(emptyList<String>())
        val calls = mutableStateOf(0)
        compose.setReadyContent {
            TestLocaleTheme {
                FiveHrStatePanel(state.value, actionLabel = "Create fixture", onAction = { calls.value++ },
                    grantors = grantors.value, onRequestAccess = { calls.value++ }) {
                    androidx.compose.material3.Text("Private fixture")
                }
            }
        }
        compose.onNodeWithText("Create fixture").performClick()
        compose.runOnIdle { assertEquals(1, calls.value); state.value = StatePanelState.NoAccess }
        compose.onNodeWithText("Private fixture").assertDoesNotExist()
        compose.onNodeWithText(testText(R.string.review_request_access)).assertDoesNotExist()
        compose.runOnIdle { grantors.value = listOf("Verified fixture owner") }
        compose.onNodeWithText("Verified fixture owner").assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.review_request_access)).performClick()
        compose.runOnIdle { assertEquals(2, calls.value) }
    }
}
