package space.thefive.hr.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.feature.auth.AccountDeletionScreen
import space.thefive.hr.feature.auth.AuthDestination
import space.thefive.hr.feature.auth.AuthUiState
import space.thefive.hr.feature.auth.AuthViewModel
import space.thefive.hr.feature.auth.MfaChallengeScreen
import space.thefive.hr.feature.auth.SignInScreen
import space.thefive.hr.feature.auth.SignUpScreen
import space.thefive.hr.feature.auth.TermsAcceptScreen
import space.thefive.hr.feature.gate.ForceUpdateGateScreen
import space.thefive.hr.feature.gate.MaintenanceGateScreen
import space.thefive.hr.feature.shell.ShellScreen
import space.thefive.hr.feature.shell.ShellUiState

/**
 * Root Navigation 3 host backed by [rememberNavBackStack] so route state survives
 * rotation and process death. Delegates legacy rendering to [LegacyBridge].
 */
@Composable
fun AppNavHost(
    shellState: ShellUiState,
    onToggleLanguage: () -> Unit,
    onRetryStatus: () -> Unit,
    pushArea: String? = null,
    onPushConsumed: () -> Unit = {},
    initialRoute: NavRoute = NavRoute.ShellHome,
    onOpenUpdateUrl: (String) -> Unit = {},
    onDismissUpdate: (Int) -> Unit = {},
    authViewModel: AuthViewModel? = null,
    legacyContent: @Composable (
        arabic: Boolean,
        onToggleLanguage: () -> Unit,
        initialArea: String?,
        onAreaConsumed: () -> Unit,
    ) -> Unit = { arabic, toggle, area, consumed ->
        LegacyBridge.LegacyWorkspaceScreen(
            arabic = arabic,
            onToggleLanguage = toggle,
            initialArea = area,
            onAreaConsumed = consumed,
        )
    },
) {
    when (val gate = shellState.gateDecision) {
        is AppGateDecision.Maintenance -> {
            MaintenanceGateScreen(
                title = gate.title,
                body = gate.body,
                onRetry = onRetryStatus,
                onToggleLanguage = onToggleLanguage,
            )
            return
        }
        is AppGateDecision.ForceUpdate -> {
            ForceUpdateGateScreen(
                latestName = gate.latestName,
                isStagingBuild = gate.isStagingBuild,
                onOpenUpdate = { onOpenUpdateUrl(gate.updateUrl) },
                onToggleLanguage = onToggleLanguage,
            )
            return
        }
        is AppGateDecision.RecommendedUpdate,
        AppGateDecision.Allowed,
        -> Unit
    }

    val backStack = rememberNavBackStack(initialRoute)
    val authState = if (authViewModel != null) {
        val collected by authViewModel.uiState.collectAsStateWithLifecycle()
        collected
    } else {
        AuthUiState()
    }

    LaunchedEffect(authState.nextDestination) {
        val dest = authState.nextDestination ?: return@LaunchedEffect
        val target: NavRoute = when (dest) {
            AuthDestination.ShellHome -> NavRoute.ShellHome
            AuthDestination.MfaChallenge -> NavRoute.MfaChallenge
            AuthDestination.TermsAccept -> NavRoute.TermsAccept
            AuthDestination.AccountDeletion -> NavRoute.AccountDeletion
            AuthDestination.SignIn -> NavRoute.SignIn
        }
        backStack.clear()
        backStack.add(target)
        authViewModel?.consumeDestination()
    }

    // Deep-link push notification taps directly into the single Legacy(section) bridge route.
    LaunchedEffect(pushArea) {
        if (!pushArea.isNullOrBlank()) {
            val target = NavRoute.Legacy(section = pushArea)
            if (backStack.lastOrNull() != target) {
                backStack.add(target)
            }
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = {
            if (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
        },
        entryProvider = entryProvider<NavKey> {
            entry<NavRoute.ShellHome> {
                ShellScreen(
                    state = shellState,
                    onToggleLanguage = onToggleLanguage,
                    onRetryStatus = onRetryStatus,
                    onOpenLegacy = {
                        backStack.add(NavRoute.Legacy(section = null))
                    },
                    onOpenSignIn = {
                        backStack.add(NavRoute.SignIn)
                    },
                    onOpenAccountDeletion = {
                        authViewModel?.loadAccountDeletionState()
                        backStack.add(NavRoute.AccountDeletion)
                    },
                    onOpenUpdateUrl = onOpenUpdateUrl,
                    onDismissUpdate = onDismissUpdate,
                )
            }
            entry<NavRoute.SignIn> {
                SignInScreen(
                    state = authState.signIn,
                    onEmailChanged = { authViewModel?.onSignInEmailChanged(it) },
                    onPasswordChanged = { authViewModel?.onSignInPasswordChanged(it) },
                    onKeepSignedInChanged = { authViewModel?.onKeepSignedInChanged(it) },
                    onSubmit = { authViewModel?.submitSignIn() },
                    onToggleLanguage = onToggleLanguage,
                    onOpenForgotPassword = { authViewModel?.openForgotPasswordSheet() },
                    onCloseForgotPassword = { authViewModel?.closeForgotPasswordSheet() },
                    onResetEmailChanged = { authViewModel?.onResetEmailChanged(it) },
                    onSubmitPasswordReset = { authViewModel?.submitPasswordReset() },
                    onOpenSignUp = { backStack.add(NavRoute.SignUp) },
                )
            }
            entry<NavRoute.SignUp> {
                SignUpScreen(
                    state = authState.signUp,
                    onFullNameChanged = { authViewModel?.onSignUpFullNameChanged(it) },
                    onCompanyNameChanged = { authViewModel?.onSignUpCompanyNameChanged(it) },
                    onEmailChanged = { authViewModel?.onSignUpEmailChanged(it) },
                    onPasswordChanged = { authViewModel?.onSignUpPasswordChanged(it) },
                    onTermsAcceptedChanged = { authViewModel?.onSignUpTermsAcceptedChanged(it) },
                    onSubmit = { authViewModel?.submitSignUp() },
                    onBackToSignIn = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        } else {
                            backStack.add(NavRoute.SignIn)
                        }
                    },
                    onToggleLanguage = onToggleLanguage,
                )
            }
            entry<NavRoute.MfaChallenge> {
                MfaChallengeScreen(
                    state = authState.mfa,
                    onCodeChanged = { authViewModel?.onMfaCodeChanged(it) },
                    onVerify = { authViewModel?.submitMfaCode() },
                    onSignOut = { authViewModel?.signOut() },
                    onToggleLanguage = onToggleLanguage,
                )
            }
            entry<NavRoute.TermsAccept> {
                TermsAcceptScreen(
                    state = authState.terms,
                    onAccept = { authViewModel?.submitTermsAcceptance() },
                    onSignOut = { authViewModel?.signOut() },
                    onToggleLanguage = onToggleLanguage,
                )
            }
            entry<NavRoute.AccountDeletion> {
                AccountDeletionScreen(
                    state = authState.accountDeletion,
                    onConfirmTextChanged = { authViewModel?.onAccountDeletionConfirmChanged(it) },
                    onConfirmDelete = { authViewModel?.confirmAccountDeletion() },
                    onBack = {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        } else {
                            backStack.add(NavRoute.ShellHome)
                        }
                    },
                    onToggleLanguage = onToggleLanguage,
                )
            }
            entry<NavRoute.Legacy> { key ->
                legacyContent(
                    shellState.isArabic,
                    onToggleLanguage,
                    key.section ?: pushArea,
                    onPushConsumed,
                )
            }
        },
    )
}
