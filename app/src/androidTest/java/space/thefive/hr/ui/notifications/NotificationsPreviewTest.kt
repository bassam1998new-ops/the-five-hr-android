package space.thefive.hr.ui.notifications

import space.thefive.hr.foundation.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import space.thefive.hr.ui.setReadyContent
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.testText

class NotificationsPreviewTest {
    @get:Rule val compose=createComposeRule()

    @Test fun marksLocalNotificationsRead(){
        compose.setReadyContent {
            var mask by remember { mutableIntStateOf(0) }
            TestLocaleTheme {
                Column(Modifier.verticalScroll(rememberScrollState())){
                    NotificationsPreview(false,mask,{mask=it},{_,_->},{})
                }
            }
        }
        compose.onNodeWithText(testText(R.string.notice_mark_all)).performScrollTo().performClick()
        compose.onNodeWithText(testText(R.string.notice_mark_all)).assertIsNotEnabled()
        compose.onNodeWithText(testText(R.string.notice_tab_unread)+" (0)").assertIsDisplayed()
    }
}
