package space.thefive.hr.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Terms acceptance gate screen shown when `/v1/session` returns `terms_required`.
 */
@Composable
fun TermsAcceptScreen(
    state: TermsAcceptUiState,
    onAccept: () -> Unit,
    onSignOut: () -> Unit,
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
        ) {
            AuthTopBar(onToggleLanguage = onToggleLanguage)

            Column(verticalArrangement = Arrangement.spacedBy(spacing.Space2)) {
                Text(
                    text = stringResource(R.string.auth_terms_title),
                    style = textStyles.screenTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("terms_title"),
                )
                Text(
                    text = stringResource(R.string.auth_terms_subtitle, state.version),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            }

            if (state.errorResId != null) {
                AuthMessageBanner(
                    text = stringResource(state.errorResId),
                    tone = AuthBannerTone.Failed,
                    assertive = true,
                    modifier = Modifier.testTag("terms_error"),
                )
            }

            AuthCard {
                val uriHandler = LocalUriHandler.current
                var showKeyClauses by remember { mutableStateOf(false) }
                Text(
                    text = stringResource(R.string.auth_terms_summary_heading),
                    style = textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                )
                Text(
                    text = stringResource(R.string.auth_terms_summary_body),
                    style = textStyles.body,
                    color = FiveHrPalette.Text,
                )
                TextButton(
                    onClick = { showKeyClauses = !showKeyClauses },
                    modifier = Modifier.testTag("terms_key_clauses_toggle"),
                ) {
                    Text(
                        text = stringResource(R.string.v13_terms_key_clauses_toggle),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
                if (showKeyClauses) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("terms_key_clauses_box"),
                        shape = RoundedCornerShape(12.dp),
                        color = FiveHrPalette.Page,
                        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.Space3),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            listOf(
                                R.string.v13_terms_clause_workspace,
                                R.string.v13_terms_clause_privacy,
                                R.string.v13_terms_clause_ai,
                            ).forEach { clauseRes ->
                                Text(
                                    text = "• ${stringResource(clauseRes)}",
                                    style = textStyles.small,
                                    color = FiveHrPalette.Text,
                                )
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                        onClick = { runCatching { uriHandler.openUri("https://thefive.space/terms") } },
                        modifier = Modifier.testTag("terms_read_full_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.v13_terms_read_full),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Brand,
                        )
                    }
                    TextButton(
                        onClick = { runCatching { uriHandler.openUri("https://thefive.space/privacy") } },
                        modifier = Modifier.testTag("terms_read_privacy_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.v13_terms_read_privacy),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Brand,
                        )
                    }
                }

                AuthPrimaryButton(
                    text = stringResource(R.string.auth_terms_accept_cta),
                    onClick = onAccept,
                    busy = state.busy,
                    modifier = Modifier.testTag("terms_accept_button"),
                )

                AuthSecondaryButton(
                    text = stringResource(R.string.auth_sign_out),
                    onClick = onSignOut,
                    enabled = !state.busy,
                    modifier = Modifier.testTag("terms_sign_out_button"),
                )
            }
        }
    }
}
