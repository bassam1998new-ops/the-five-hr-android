package space.thefive.hr.core.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.ui.theme.TheFiveHrTheme

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SharedPrimitivesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun undoControllerSupportsAllFourClassesAndCallbacks() {
        val controller = UndoController()
        var undone = 0

        // CLIENT_REVERSIBLE
        controller.show("Saved locally", UndoClass.CLIENT_REVERSIBLE, onUndo = { undone++ })
        assertEquals(UndoClass.CLIENT_REVERSIBLE, controller.currentEvent.value?.undoClass)
        controller.performUndo()
        assertEquals(1, undone)
        assertNull(controller.currentEvent.value)

        // SERVER_COMPENSATING
        controller.show("Updated on server", UndoClass.SERVER_COMPENSATING, onUndo = { undone++ })
        assertEquals(UndoClass.SERVER_COMPENSATING, controller.currentEvent.value?.undoClass)
        controller.performUndo()
        assertEquals(2, undone)
        assertNull(controller.currentEvent.value)

        // DELAYED_COMMIT
        controller.show("Queued", UndoClass.DELAYED_COMMIT, onUndo = { undone++ })
        assertEquals(UndoClass.DELAYED_COMMIT, controller.currentEvent.value?.undoClass)
        controller.performUndo()
        assertEquals(3, undone)
        assertNull(controller.currentEvent.value)

        // IRREVERSIBLE must ignore performUndo and require explicit dismiss
        controller.show("Deleted permanently", UndoClass.IRREVERSIBLE, onUndo = { undone++ })
        assertEquals(UndoClass.IRREVERSIBLE, controller.currentEvent.value?.undoClass)
        controller.performUndo()
        assertEquals(3, undone)
        assertNotNull(controller.currentEvent.value)
        controller.dismiss()
        assertNull(controller.currentEvent.value)
    }

    @Test
    fun requestAccessDialogHidesSendButtonWhenGrantorCountIsZero() {
        var submitted = false
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    RequestAccessDialog(
                        sectionTitle = "Payroll",
                        grantorCount = 0,
                        onDismiss = {},
                        onSubmit = { submitted = true },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("request_access_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("request_access_unavailable").assertIsDisplayed()
        composeRule.onNodeWithTag("request_access_submit").assertDoesNotExist()
        assertFalse(submitted)
    }

    @Test
    fun requestAccessDialogSubmitsWhenGrantorCountIsPositive() {
        var submitted = false
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    RequestAccessDialog(
                        sectionTitle = "Payroll",
                        grantorCount = 2,
                        onDismiss = {},
                        onSubmit = { submitted = true },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("request_access_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("request_access_submit").assertIsDisplayed().performClick()
        assertTrue(submitted)
    }

    @Test
    fun undoToastHostRendersToastAndTriggersUndo() {
        val controller = UndoController()
        var undone = false
        controller.show("Profile saved", UndoClass.SERVER_COMPENSATING, onUndo = { undone = true })

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    UndoToastHost(controller = controller)
                }
            }
        }

        composeRule.onNodeWithTag("undo_toast").assertIsDisplayed()
        composeRule.onNodeWithTag("undo_toast_action").performClick()
        assertTrue(undone)
    }
}
