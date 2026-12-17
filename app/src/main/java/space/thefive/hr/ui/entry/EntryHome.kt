package space.thefive.hr.ui.entry

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.FiveCard
import space.thefive.hr.ui.components.FiveField
import space.thefive.hr.ui.components.FivePrimaryButton
import space.thefive.hr.ui.components.FiveSecondaryButton

@Composable
fun EntryHome(modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    var entered by rememberSaveable { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var attempted by remember { mutableStateOf(false) }
    var homeState by rememberSaveable { mutableStateOf(PreviewState.Empty) }
    val validEmail = email.endsWith("@example.test") && email.substringBefore("@").isNotBlank()
    fun exit() { entered = false; email = ""; password = ""; attempted = false; homeState = PreviewState.Empty }
    BackHandler(entered) { exit() }
    Column(modifier.imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
        Text(stringResource(R.string.foundation_description), style = MaterialTheme.typography.bodyMedium)
        if (!entered) {
            Text(stringResource(R.string.preview_sign_in), style = MaterialTheme.typography.titleLarge)
            FiveCard {
                FiveField(label = stringResource(R.string.preview_email), value = email,
                    onValueChange = { email = it },
                    error = if (attempted && !validEmail) stringResource(R.string.preview_email_error) else null,
                    hint = stringResource(R.string.preview_email_hint))
                OutlinedTextField(value = password, onValueChange = { password = it },
                    label = { Text(stringResource(R.string.preview_password)) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = MaterialTheme.shapes.medium,
                    isError = attempted && password.isBlank(),
                    supportingText = { Text(stringResource(R.string.preview_password_hint)) })
                FivePrimaryButton(stringResource(R.string.preview_enter), onClick = {
                    attempted = true
                    if (validEmail && password.isNotBlank()) { password = ""; email = ""; entered = true }
                })
            }
        } else {
            Text(stringResource(R.string.preview_home), style = MaterialTheme.typography.headlineMedium)
            PreviewPanel(homeState, stringResource(R.string.preview_home_empty), onRetry = { homeState = PreviewState.Ready }) {
                Text(stringResource(R.string.preview_sample_company), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.preview_sample_notice))
                Text(stringResource(R.string.preview_people_count) + ": 3")
                Text(stringResource(R.string.preview_requests_count) + ": 1")
            }
            Text(stringResource(R.string.preview_no_backend))
            content()
            FiveSecondaryButton(stringResource(R.string.preview_exit), onClick = { exit() })
            PreviewStates(homeState) { homeState = it }
        }
    }
}
