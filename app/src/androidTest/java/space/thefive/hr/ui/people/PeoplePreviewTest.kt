package space.thefive.hr.ui.people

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
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.theme.TheFiveHrTheme

class PeoplePreviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun searchesAndOpensSampleProfile() {
        compose.setContent {
            TheFiveHrTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { PeoplePreview() }
            }
        }
        compose.onNodeWithText("Employees").performClick()
        compose.onNodeWithContentDescription("Search employees").performTextInput("DEMO-002")
        compose.onNodeWithText("Sample employee 2").performScrollTo().performClick()
        compose.onNodeWithText("DEMO-002").performScrollTo().assertIsDisplayed()
    }
}
