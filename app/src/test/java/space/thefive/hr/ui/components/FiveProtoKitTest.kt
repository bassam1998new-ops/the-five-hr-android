package space.thefive.hr.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class FiveProtoKitTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun render(
        arabic: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            val context = LocalContext.current
            val config = LocalConfiguration.current
            val locale = Locale.forLanguageTag(if (arabic) "ar" else "en")
            val localized = remember(context, config, arabic) {
                context.createConfigurationContext(
                    Configuration(config).apply {
                        setLocale(locale)
                        setLayoutDirection(locale)
                    },
                )
            }
            val direction = if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalFiveHrResources provides localized.resources,
                LocalFiveHrDirection provides direction,
                LocalLayoutDirection provides direction,
            ) {
                TheFiveHrTheme(isRtlOverride = arabic) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun protoSearchBarClearsQueryAndPillButtonTriggersAction() {
        var clicked = false
        var currentQuery = ""
        render {
            var q by remember { mutableStateOf("Nadia") }
            Column(modifier = Modifier.padding(16.dp)) {
                FiveProtoSearchBar(
                    query = q,
                    onQueryChange = {
                        q = it
                        currentQuery = it
                    },
                    placeholder = "Search people",
                    clearDescription = "Clear search",
                    inputTestTag = "kit_search_input",
                    clearTestTag = "kit_search_clear",
                )
                FiveProtoPillButton(
                    label = "Save",
                    onClick = { clicked = true },
                    variant = FiveProtoButtonVariant.PrimaryBlack,
                    leadingGlyph = "check",
                    modifier = Modifier.testTag("kit_pill_btn"),
                )
            }
        }

        composeRule.onNodeWithTag("kit_search_clear").assertIsDisplayed().performClick()
        assertEquals("", currentQuery)
        composeRule.onNodeWithTag("kit_pill_btn").performClick()
        assertTrue(clicked)
    }

    @Test
    fun protoGroupedCardHeroAndFieldRenderInArabicRtl() {
        var phone = ""
        var rowTapped = false
        render(arabic = true) {
            var p by remember { mutableStateOf("") }
            Column(modifier = Modifier.padding(16.dp)) {
                FiveProtoHeroCard(modifier = Modifier.testTag("kit_hero")) {
                    Text("SAR 13,500.00", color = FiveHrPalette.Surface)
                }
                FiveProtoGroupedCard(modifier = Modifier.testTag("kit_group")) {
                    FiveProtoListRow(
                        title = "نادية حسن",
                        subtitle = "الموارد البشرية",
                        showDivider = true,
                        onClick = { rowTapped = true },
                        modifier = Modifier.testTag("kit_row"),
                    )
                }
                FiveProtoField(
                    value = p,
                    onValueChange = {
                        p = it
                        phone = it
                    },
                    label = "رقم الهاتف",
                    placeholder = "+966 50 000 0101",
                    keyboardType = KeyboardType.Phone,
                    inputTestTag = "kit_phone_field",
                )
            }
        }

        composeRule.onNodeWithTag("kit_hero").assertIsDisplayed()
        composeRule.onNodeWithTag("kit_group").assertIsDisplayed()
        composeRule.onNodeWithTag("kit_row").performClick()
        assertTrue(rowTapped)
        composeRule.onNodeWithTag("kit_phone_field").performTextInput("+966500000101")
        assertEquals("+966500000101", phone)
        composeRule.onNodeWithText("رقم الهاتف").assertIsDisplayed()
    }

    @Test
    fun textRulesFormatsOffsetIsoTimestampsAndFriendlyUserAgents() {
        val today = java.time.LocalDate.of(2026, 12, 31)
        val utc = java.time.ZoneId.of("UTC")
        assertEquals(
            "03:59",
            FiveTextRules.formatShortWhen("2026-12-31T03:59:36.579388+00:00", today = today, isArabic = false, zoneId = utc),
        )
        assertEquals(
            "20 Dec",
            FiveTextRules.formatShortWhen("2026-12-20T02:03:23.296+00:00", today = today, isArabic = false, zoneId = utc),
        )
        assertEquals(
            "20 ديسمبر",
            FiveTextRules.formatShortWhen("2026-12-20T02:03:23.296+00:00", today = today, isArabic = true, zoneId = utc),
        )
        assertEquals("Android App", FiveTextRules.formatFriendlyUserAgent("ktor-client", isArabic = false))
        assertEquals("تطبيق أندرويد", FiveTextRules.formatFriendlyUserAgent("ktor-client", isArabic = true))
        assertEquals("API Client", FiveTextRules.formatFriendlyUserAgent("node", isArabic = false))
        assertEquals(
            "Windows Browser",
            FiveTextRules.formatFriendlyUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64)", isArabic = false),
        )
        assertEquals("Pixel 8", FiveTextRules.formatFriendlyUserAgent("Pixel 8", isArabic = false))
    }
}
