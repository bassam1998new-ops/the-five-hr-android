package space.thefive.hr.ui

import android.content.res.Configuration
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import space.thefive.hr.ui.theme.TheFiveHrTheme
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.components.LocalFiveHrDirection

fun testLocale(): Locale = Locale.forLanguageTag(
    InstrumentationRegistry.getArguments().getString("uiLocale") ?: "en")

fun testText(id: Int): String {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val locale = testLocale()
    val config = Configuration(context.resources.configuration).apply {
        setLocale(locale); setLayoutDirection(locale)
    }
    return context.createConfigurationContext(config).getString(id)
}

@Composable
fun TestLocaleTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val base = LocalConfiguration.current
    val locale = testLocale()
    val rtl = locale.language == "ar"
    val local = remember(context, base, locale) {
        context.createConfigurationContext(Configuration(base).apply {
            setLocale(locale); setLayoutDirection(locale)
        })
    }
    CompositionLocalProvider(LocalContext provides local,
        LocalConfiguration provides local.resources.configuration,
        LocalFiveHrResources provides local.resources,
        LocalFiveHrDirection provides if(rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
        LocalLayoutDirection provides if(rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        TheFiveHrTheme(isRtlOverride=rtl,content=content)
    }
}

fun androidx.compose.ui.test.junit4.ComposeTestRule.awaitVisible(label: String): androidx.compose.ui.test.SemanticsNodeInteraction {
    val node = onNodeWithText(label)
    try {
        waitUntil(20000) { runCatching { node.isDisplayed() }.getOrDefault(false) }
    } catch (e: Throwable) {
        runCatching {
            val roots=onAllNodes(isRoot(),useUnmergedTree=true)
            roots.fetchSemanticsNodes().indices.forEach { roots[it].printToLog("FiveHrUiTest") }
        }
        throw e
    }
    return node
}

fun androidx.compose.ui.test.junit4.ComposeTestRule.awaitNode(label: String): androidx.compose.ui.test.SemanticsNodeInteraction {
    val node = onNodeWithText(label)
    waitUntil(20000) { runCatching { onAllNodesWithText(label).fetchSemanticsNodes().size == 1 }.getOrDefault(false) }
    return node
}

/** Wait for the actual Compose root, then its initial idle frame before using finders.
 * For activity-owned content, call this after the activity has launched. */
fun androidx.compose.ui.test.junit4.ComposeTestRule.awaitContentReady() {
    waitForIdle()
    waitUntil(20000) {
        runCatching { onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            .getOrDefault(false)
    }
    waitForIdle()
}

fun androidx.compose.ui.test.junit4.ComposeContentTestRule.setReadyContent(content: @Composable () -> Unit) {
    setContent(content)
    awaitContentReady()
}
