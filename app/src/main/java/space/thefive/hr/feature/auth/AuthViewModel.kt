package space.thefive.hr.feature.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.core.auth.AuthRepository
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.network.AccountDeletionState
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.MfaFactorItem

enum class AuthDestination {
    Home,
    ShellHome,
    MfaChallenge,
    TermsAccept,
    AccountDeletion,
    SignIn,
}

data class SignInUiState(
    val email: String = "",
    val password: String = "",
    val keepSignedIn: Boolean = true,
    val busy: Boolean = false,
    @StringRes val errorResId: Int? = null,
    val forgotSheetOpen: Boolean = false,
    val resetEmail: String = "",
    val resetBusy: Boolean = false,
    val resetSent: Boolean = false,
    @StringRes val resetErrorResId: Int? = null,
)

data class SignUpUiState(
    val fullName: String = "",
    val companyName: String = "",
    val email: String = "",
    val password: String = "",
    val termsAccepted: Boolean = false,
    val busy: Boolean = false,
    val verificationSent: Boolean = false,
    @StringRes val errorResId: Int? = null,
)

data class MfaChallengeUiState(
    val factors: List<MfaFactorItem> = emptyList(),
    val selectedFactorId: String? = null,
    val code: String = "",
    val busy: Boolean = false,
    val loadingFactors: Boolean = false,
    @StringRes val errorResId: Int? = null,
)

data class TermsAcceptUiState(
    val version: String = "2026-11",
    val busy: Boolean = false,
    @StringRes val errorResId: Int? = null,
)

data class AccountDeletionUiState(
    val state: AccountDeletionState? = null,
    val confirmText: String = "",
    val loading: Boolean = false,
    val busy: Boolean = false,
    val deleted: Boolean = false,
    @StringRes val errorResId: Int? = null,
)

data class AuthUiState(
    val signIn: SignInUiState = SignInUiState(),
    val signUp: SignUpUiState = SignUpUiState(),
    val mfa: MfaChallengeUiState = MfaChallengeUiState(),
    val terms: TermsAcceptUiState = TermsAcceptUiState(),
    val accountDeletion: AccountDeletionUiState = AccountDeletionUiState(),
    val nextDestination: AuthDestination? = null,
)

/**
 * State holder for the Slice 1 authentication, MFA, Terms acceptance, and account deletion flows.
 * Maps API failures to calm localized string resources without surfacing raw HTTP or error codes.
 */
class AuthViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val sessionExpiredEvents: SharedFlow<Unit>
        get() = authRepository.sessionExpiredEvents

    private var isBootstrapping = false

    fun consumeDestination() {
        _uiState.update { it.copy(nextDestination = null) }
    }

    fun onSessionExpired() {
        _uiState.value = AuthUiState()
        viewModelScope.launch {
            authRepository.onSessionExpiredCleanup()
        }
    }

    /**
     * Cold-start session bootstrap:
     * - If an in-memory access token exists, verify session and route accordingly.
     * - If a persisted refresh token exists, perform a single-flight refresh.
     *   - On auth rejection, clear local tokens and route to [AuthDestination.SignIn].
     *   - On [AuthTokenOwner.TransientRefreshException] (offline/5xx), preserve tokens and route to [AuthDestination.SignIn].
     * - If neither token exists, route straight to [AuthDestination.SignIn].
     */
    fun bootstrapSession() {
        if (isBootstrapping) return
        isBootstrapping = true
        viewModelScope.launch {
            try {
                if (authRepository.hasActiveAccessToken()) {
                    resolvePostAuthSession(routeToSignInOnFailure = true)
                    return@launch
                }
                val refreshToken = authRepository.readRefreshToken()
                if (refreshToken.isNullOrBlank()) {
                    _uiState.update { it.copy(nextDestination = AuthDestination.SignIn) }
                    return@launch
                }
                try {
                    authRepository.refreshSession()
                    resolvePostAuthSession(routeToSignInOnFailure = true)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: AuthTokenOwner.TransientRefreshException) {
                    _uiState.update { it.copy(nextDestination = AuthDestination.SignIn) }
                } catch (_: Throwable) {
                    authRepository.clearSessionTokensLocally()
                    _uiState.update { it.copy(nextDestination = AuthDestination.SignIn) }
                }
            } finally {
                isBootstrapping = false
            }
        }
    }

    // ---- Sign In ----

    fun onSignInEmailChanged(value: String) {
        _uiState.update { it.copy(signIn = it.signIn.copy(email = value, errorResId = null)) }
    }

    fun onSignInPasswordChanged(value: String) {
        _uiState.update { it.copy(signIn = it.signIn.copy(password = value, errorResId = null)) }
    }

    fun onKeepSignedInChanged(value: Boolean) {
        _uiState.update { it.copy(signIn = it.signIn.copy(keepSignedIn = value)) }
    }

    fun submitSignIn() {
        val form = _uiState.value.signIn
        if (form.busy) return
        val email = form.email.trim()
        if (email.isEmpty() || !email.contains("@")) {
            _uiState.update {
                it.copy(signIn = it.signIn.copy(errorResId = R.string.auth_error_invalid_email))
            }
            return
        }
        if (form.password.isBlank()) {
            _uiState.update {
                it.copy(signIn = it.signIn.copy(errorResId = R.string.auth_error_password_required))
            }
            return
        }
        _uiState.update { it.copy(signIn = it.signIn.copy(busy = true, errorResId = null)) }
        viewModelScope.launch {
            when (
                val signInResult = authRepository.signIn(
                    email = email,
                    password = form.password,
                    persistRefresh = form.keepSignedIn,
                )
            ) {
                is ApiResult.Success -> resolvePostAuthSession()
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            signIn = it.signIn.copy(
                                busy = false,
                                errorResId = mapSignInFailure(signInResult.code),
                            ),
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            signIn = it.signIn.copy(
                                busy = false,
                                errorResId = R.string.auth_error_network,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun openForgotPasswordSheet() {
        val email = _uiState.value.signIn.email
        _uiState.update {
            it.copy(
                signIn = it.signIn.copy(
                    forgotSheetOpen = true,
                    resetEmail = email,
                    resetSent = false,
                    resetErrorResId = null,
                ),
            )
        }
    }

    fun closeForgotPasswordSheet() {
        _uiState.update {
            it.copy(
                signIn = it.signIn.copy(
                    forgotSheetOpen = false,
                    resetBusy = false,
                    resetErrorResId = null,
                ),
            )
        }
    }

    fun onResetEmailChanged(value: String) {
        _uiState.update {
            it.copy(
                signIn = it.signIn.copy(
                    resetEmail = value,
                    resetErrorResId = null,
                    resetSent = false,
                ),
            )
        }
    }

    fun submitPasswordReset() {
        val form = _uiState.value.signIn
        if (form.resetBusy) return
        val email = form.resetEmail.trim()
        if (email.isEmpty() || !email.contains("@")) {
            _uiState.update {
                it.copy(signIn = it.signIn.copy(resetErrorResId = R.string.auth_error_invalid_email))
            }
            return
        }
        _uiState.update {
            it.copy(signIn = it.signIn.copy(resetBusy = true, resetErrorResId = null))
        }
        viewModelScope.launch {
            when (authRepository.requestPasswordReset(email)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            signIn = it.signIn.copy(
                                resetBusy = false,
                                resetSent = true,
                            ),
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            signIn = it.signIn.copy(
                                resetBusy = false,
                                resetErrorResId = R.string.auth_error_generic,
                            ),
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            signIn = it.signIn.copy(
                                resetBusy = false,
                                resetErrorResId = R.string.auth_error_network,
                            ),
                        )
                    }
                }
            }
        }
    }

    // ---- Sign Up ----

    fun onSignUpFullNameChanged(value: String) {
        _uiState.update { it.copy(signUp = it.signUp.copy(fullName = value, errorResId = null)) }
    }

    fun onSignUpCompanyNameChanged(value: String) {
        _uiState.update { it.copy(signUp = it.signUp.copy(companyName = value, errorResId = null)) }
    }

    fun onSignUpEmailChanged(value: String) {
        _uiState.update { it.copy(signUp = it.signUp.copy(email = value, errorResId = null)) }
    }

    fun onSignUpPasswordChanged(value: String) {
        _uiState.update { it.copy(signUp = it.signUp.copy(password = value, errorResId = null)) }
    }

    fun onSignUpTermsAcceptedChanged(value: Boolean) {
        _uiState.update { it.copy(signUp = it.signUp.copy(termsAccepted = value, errorResId = null)) }
    }

    fun submitSignUp() {
        val form = _uiState.value.signUp
        if (form.busy) return
        if (form.fullName.isBlank()) {
            _uiState.update {
                it.copy(signUp = it.signUp.copy(errorResId = R.string.auth_error_full_name_required))
            }
            return
        }
        if (form.companyName.isBlank()) {
            _uiState.update {
                it.copy(signUp = it.signUp.copy(errorResId = R.string.auth_error_company_required))
            }
            return
        }
        if (form.email.isBlank() || !form.email.contains("@")) {
            _uiState.update {
                it.copy(signUp = it.signUp.copy(errorResId = R.string.auth_error_invalid_email))
            }
            return
        }
        if (form.password.length < 8) {
            _uiState.update {
                it.copy(signUp = it.signUp.copy(errorResId = R.string.auth_error_password_short))
            }
            return
        }
        if (!form.termsAccepted) {
            _uiState.update {
                it.copy(signUp = it.signUp.copy(errorResId = R.string.auth_error_terms_unchecked))
            }
            return
        }
        _uiState.update { it.copy(signUp = it.signUp.copy(busy = true, errorResId = null)) }
        viewModelScope.launch {
            when (
                val result = authRepository.signUp(
                    fullName = form.fullName,
                    companyName = form.companyName,
                    email = form.email,
                    password = form.password,
                    acceptTerms = true,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            signUp = it.signUp.copy(
                                busy = false,
                                verificationSent = true,
                                errorResId = null,
                            ),
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            signUp = it.signUp.copy(
                                busy = false,
                                errorResId = mapSignUpFailure(result.code),
                            ),
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            signUp = it.signUp.copy(
                                busy = false,
                                errorResId = R.string.auth_error_network,
                            ),
                        )
                    }
                }
            }
        }
    }

    // ---- MFA Challenge ----

    fun loadMfaFactors() {
        _uiState.update { it.copy(mfa = it.mfa.copy(loadingFactors = true, errorResId = null)) }
        viewModelScope.launch {
            when (val result = authRepository.listMfaFactors()) {
                is ApiResult.Success -> {
                    val factors = result.data.factors
                    _uiState.update { state ->
                        val selected = state.mfa.selectedFactorId
                            ?.takeIf { id -> factors.any { it.id == id } }
                            ?: factors.firstOrNull()?.id
                        state.copy(
                            mfa = state.mfa.copy(
                                factors = factors,
                                selectedFactorId = selected,
                                loadingFactors = false,
                            ),
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            mfa = it.mfa.copy(
                                loadingFactors = false,
                                errorResId = R.string.auth_error_generic,
                            ),
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            mfa = it.mfa.copy(
                                loadingFactors = false,
                                errorResId = R.string.auth_error_network,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun onMfaFactorSelected(factorId: String) {
        _uiState.update { it.copy(mfa = it.mfa.copy(selectedFactorId = factorId, errorResId = null)) }
    }

    fun onMfaCodeChanged(raw: String) {
        val digitsOnly = raw.filter { it in '0'..'9' }.take(6)
        _uiState.update { it.copy(mfa = it.mfa.copy(code = digitsOnly, errorResId = null)) }
    }

    fun submitMfaCode() {
        val mfa = _uiState.value.mfa
        if (mfa.busy) return
        val factorId = mfa.selectedFactorId ?: mfa.factors.firstOrNull()?.id
        if (factorId.isNullOrBlank()) {
            _uiState.update {
                it.copy(mfa = it.mfa.copy(errorResId = R.string.auth_error_mfa_no_factor))
            }
            return
        }
        if (mfa.code.length != 6) {
            _uiState.update {
                it.copy(mfa = it.mfa.copy(errorResId = R.string.auth_error_mfa_code_length))
            }
            return
        }
        _uiState.update { it.copy(mfa = it.mfa.copy(busy = true, errorResId = null)) }
        viewModelScope.launch {
            when (
                val result = authRepository.verifyMfa(
                    factorId = factorId,
                    code = mfa.code,
                    persistRefresh = _uiState.value.signIn.keepSignedIn,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(mfa = it.mfa.copy(busy = false, code = "")) }
                    resolvePostAuthSession()
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            mfa = it.mfa.copy(
                                busy = false,
                                errorResId = mapMfaFailure(result.code),
                            ),
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            mfa = it.mfa.copy(
                                busy = false,
                                errorResId = R.string.auth_error_network,
                            ),
                        )
                    }
                }
            }
        }
    }

    // ---- Terms Acceptance ----

    fun submitTermsAcceptance() {
        val terms = _uiState.value.terms
        if (terms.busy) return
        _uiState.update { it.copy(terms = it.terms.copy(busy = true, errorResId = null)) }
        viewModelScope.launch {
            when (authRepository.acceptTerms(version = terms.version)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(terms = it.terms.copy(busy = false)) }
                    resolvePostAuthSession()
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            terms = it.terms.copy(
                                busy = false,
                                errorResId = R.string.auth_error_generic,
                            ),
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            terms = it.terms.copy(
                                busy = false,
                                errorResId = R.string.auth_error_network,
                            ),
                        )
                    }
                }
            }
        }
    }

    // ---- Account Deletion ----

    fun loadAccountDeletionState() {
        _uiState.update {
            it.copy(
                accountDeletion = it.accountDeletion.copy(
                    loading = true,
                    errorResId = null,
                    deleted = false,
                ),
            )
        }
        viewModelScope.launch {
            when (val result = authRepository.fetchAccountDeletionState()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            accountDeletion = it.accountDeletion.copy(
                                state = result.data,
                                loading = false,
                                errorResId = null,
                            ),
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            accountDeletion = it.accountDeletion.copy(
                                loading = false,
                                errorResId = R.string.auth_error_generic,
                            ),
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            accountDeletion = it.accountDeletion.copy(
                                loading = false,
                                errorResId = R.string.auth_error_network,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun onAccountDeletionConfirmChanged(value: String) {
        _uiState.update {
            it.copy(
                accountDeletion = it.accountDeletion.copy(
                    confirmText = value,
                    errorResId = null,
                ),
            )
        }
    }

    fun confirmAccountDeletion() {
        val deletion = _uiState.value.accountDeletion
        if (deletion.busy) return
        val expected = deletion.state?.confirmation?.ifBlank { "DELETE" } ?: "DELETE"
        if (deletion.state?.canDelete != true || deletion.confirmText.trim() != expected) {
            return
        }
        _uiState.update {
            it.copy(accountDeletion = it.accountDeletion.copy(busy = true, errorResId = null))
        }
        viewModelScope.launch {
            when (val result = authRepository.confirmAccountDeletion(deletion.confirmText.trim())) {
                is ApiResult.Success -> {
                    if (result.data.deleted) {
                        _uiState.update {
                            it.copy(
                                accountDeletion = AccountDeletionUiState(deleted = true),
                                nextDestination = AuthDestination.SignIn,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                accountDeletion = it.accountDeletion.copy(
                                    busy = false,
                                    errorResId = R.string.auth_error_generic,
                                ),
                            )
                        }
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            accountDeletion = it.accountDeletion.copy(
                                busy = false,
                                errorResId = R.string.auth_error_generic,
                            ),
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            accountDeletion = it.accountDeletion.copy(
                                busy = false,
                                errorResId = R.string.auth_error_network,
                            ),
                        )
                    }
                }
            }
        }
    }

    // ---- Shared Sign Out & Post-Auth Session Routing ----

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            _uiState.update {
                AuthUiState(nextDestination = AuthDestination.SignIn)
            }
        }
    }

    private suspend fun resolvePostAuthSession(routeToSignInOnFailure: Boolean = false) {
        when (val sessionResult = authRepository.fetchSession()) {
            is ApiResult.Success -> {
                _uiState.update {
                    it.copy(
                        signIn = it.signIn.copy(busy = false, password = "", errorResId = null),
                        nextDestination = AuthDestination.Home,
                    )
                }
            }
            is ApiResult.Failure -> {
                val destination = when (sessionResult.code) {
                    "mfa_required" -> {
                        loadMfaFactors()
                        AuthDestination.MfaChallenge
                    }
                    "terms_required" -> AuthDestination.TermsAccept
                    "workspace_suspended" -> {
                        loadAccountDeletionState()
                        AuthDestination.AccountDeletion
                    }
                    else -> null
                }
                if (destination != null) {
                    _uiState.update {
                        it.copy(
                            signIn = it.signIn.copy(busy = false, password = "", errorResId = null),
                            nextDestination = destination,
                        )
                    }
                } else if (routeToSignInOnFailure) {
                    _uiState.update {
                        it.copy(
                            signIn = it.signIn.copy(busy = false, errorResId = null),
                            nextDestination = AuthDestination.SignIn,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            signIn = it.signIn.copy(
                                busy = false,
                                errorResId = mapSignInFailure(sessionResult.code),
                            ),
                        )
                    }
                }
            }
            is ApiResult.NetworkError -> {
                if (routeToSignInOnFailure) {
                    _uiState.update {
                        it.copy(
                            signIn = it.signIn.copy(busy = false, errorResId = null),
                            nextDestination = AuthDestination.SignIn,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            signIn = it.signIn.copy(
                                busy = false,
                                errorResId = R.string.auth_error_network,
                            ),
                        )
                    }
                }
            }
        }
    }

    @StringRes
    private fun mapSignInFailure(code: String): Int = when (code) {
        "invalid_credentials",
        "invalid_grant",
        "unauthenticated",
        "unauthorized",
        "http_401",
        -> R.string.auth_error_invalid_credentials
        "account_disabled",
        "user_disabled",
        "forbidden",
        -> R.string.auth_error_account_disabled
        "email_not_confirmed" -> R.string.auth_error_email_unconfirmed
        else -> R.string.auth_error_generic
    }

    @StringRes
    private fun mapSignUpFailure(code: String): Int = when (code) {
        "email_exists",
        "user_already_exists",
        "conflict",
        -> R.string.auth_error_email_in_use
        "weak_password" -> R.string.auth_error_password_short
        "not_available",
        "http_501",
        -> R.string.v13_sign_up_hold_notice
        else -> R.string.auth_error_generic
    }

    @StringRes
    private fun mapMfaFailure(code: String): Int = when (code) {
        "invalid_code",
        "invalid_mfa_code",
        "invalid_otp",
        -> R.string.auth_error_mfa_invalid
        else -> R.string.auth_error_generic
    }
}
