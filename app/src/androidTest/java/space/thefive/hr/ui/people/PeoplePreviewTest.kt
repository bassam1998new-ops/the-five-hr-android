package space.thefive.hr.ui.people

import space.thefive.hr.foundation.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import space.thefive.hr.ui.setReadyContent
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.testText

class PeoplePreviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun searchesAndOpensSampleProfile() {
        compose.setReadyContent {
            TestLocaleTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { PeoplePreview() }
            }
        }
        compose.onNodeWithText(testText(R.string.people_title)).performClick()
        compose.onNodeWithContentDescription(testText(R.string.people_search)).performTextInput("DEMO-002")
        compose.onNodeWithText(testText(R.string.people_sample_two)).performScrollTo().performClick()
        compose.onNodeWithText("DEMO-002").performScrollTo().assertIsDisplayed()
    }
}
