package space.thefive.hr.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import space.thefive.hr.ui.setReadyContent
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.testText

class FiveNavigationChromeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun segmentedSelectionAndTrailingActionStayAccessible() {
        val selected = mutableIntStateOf(0)
        val enabled = mutableStateOf(true)
        val calendar = testText(R.string.att_calendar)
        val person = testText(R.string.att_by_person)
        val markAll = testText(R.string.notice_mark_all)
        compose.setReadyContent {
            TestLocaleTheme {
                Column {
                    FiveHrTopBar(testText(R.string.review_notifications), {}) {
                        FiveHrTopBarAction(markAll, { enabled.value = false }, enabled.value)
                    }
                    FiveHrSegmentedControl(listOf(calendar, person), selected.intValue) { selected.intValue = it }
                }
            }
        }
        compose.onNodeWithText(calendar).assertIsSelected()
        compose.onNodeWithText(person).performClick().assertIsSelected()
        compose.onNodeWithText(calendar).assertIsNotSelected()
        compose.onNodeWithText(markAll).performClick().assertIsNotEnabled()
    }
}
