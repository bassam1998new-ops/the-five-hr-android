package space.thefive.hr.ui.notifications

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.theme.TheFiveHrTheme

class NotificationsPreviewTest {
    @get:Rule val compose=createComposeRule()

    @Test fun marksLocalNotificationsRead(){
        compose.setContent {
            var mask by remember { mutableIntStateOf(0) }
            TheFiveHrTheme {
                Column(Modifier.verticalScroll(rememberScrollState())){
                    NotificationsPreview(false,mask,{mask=it},{_,_->},{})
                }
            }
        }
        compose.onNodeWithText("Mark all read").performScrollTo().performClick()
        compose.onNodeWithText("Mark all read").assertIsNotEnabled()
        compose.onNodeWithText("Unread (0)").assertIsDisplayed()
    }
}
