package space.thefive.hr.ui.profile

import space.thefive.hr.foundation.R
import androidx.compose.foundation.layout.*
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import space.thefive.hr.ui.entry.LocalPreviewChrome
import space.thefive.hr.ui.entry.PreviewChrome
import space.thefive.hr.ui.components.FiveHrScreenScaffold
import space.thefive.hr.ui.components.FiveHrTopBar
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import space.thefive.hr.ui.setReadyContent
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.testText
import space.thefive.hr.ui.awaitVisible
import space.thefive.hr.ui.awaitNode

class ProfilePreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun dirtyEditRequiresDiscardConfirmation(){
        compose.setReadyContent { TestLocaleTheme {
            val chrome = remember {
                object : PreviewChrome {
                    @Composable override fun Render(title: String, onBack: (() -> Unit)?,
                        actions: @Composable RowScope.() -> Unit, footer: (@Composable () -> Unit)?, content: @Composable () -> Unit) {
                        val toast = remember { SnackbarHostState() }
                        FiveHrScreenScaffold(topBar = { FiveHrTopBar(title, onBack ?: {}, actions) },
                            bottomBar = {}, toastHostState = toast) { padding ->
                            Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) { content() }
                                footer?.invoke()
                            }
                        }
                    }
                }
            }
            CompositionLocalProvider(LocalPreviewChrome provides chrome) { ProfilePreview{} }
        } }
        compose.onNodeWithContentDescription(testText(R.string.profile_edit)).assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription(testText(R.string.profile_name)).performTextReplacement("Sample edit")
        compose.onNodeWithText(testText(R.string.profile_save)).assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText(testText(R.string.att_cancel)).assertIsDisplayed().performClick()
        compose.awaitVisible(testText(R.string.leave_discard)).assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.leave_discard_action)).performClick()
        compose.onNodeWithContentDescription(testText(R.string.profile_edit)).assertIsDisplayed().assertIsEnabled()
    }
}
