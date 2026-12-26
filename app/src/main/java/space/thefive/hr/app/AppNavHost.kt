package space.thefive.hr.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.core.push.DeepLinkRouter
import space.thefive.hr.core.push.PushTarget
import space.thefive.hr.core.ui.UndoController
import space.thefive.hr.core.ui.UndoToastHost
import space.thefive.hr.feature.attendance.AttendanceScreen
import space.thefive.hr.feature.attendance.AttendanceUiState
import space.thefive.hr.feature.attendance.AttendanceViewModel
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
import space.thefive.hr.feature.home.HomeScreen
import space.thefive.hr.feature.home.HomeUiState
import space.thefive.hr.feature.home.HomeViewModel
import space.thefive.hr.feature.leave.LeaveScreen
import space.thefive.hr.feature.leave.LeaveUiState
import space.thefive.hr.feature.leave.LeaveViewModel
import space.thefive.hr.feature.notifications.NotificationsScreen
import space.thefive.hr.feature.notifications.NotificationsUiState
import space.thefive.hr.feature.notifications.NotificationsViewModel
import space.thefive.hr.feature.payroll.PayslipsScreen
import space.thefive.hr.feature.payroll.PayslipsUiState
import space.thefive.hr.feature.payroll.PayslipsViewModel
import space.thefive.hr.feature.people.PeopleDocumentsScreen
import space.thefive.hr.feature.people.PeopleDocumentsTab
import space.thefive.hr.feature.people.PeopleDocumentsUiState
import space.thefive.hr.feature.people.PeopleDocumentsViewModel
import space.thefive.hr.feature.profile.ProfileScreen
import space.thefive.hr.feature.profile.ProfileUiState
import space.thefive.hr.feature.profile.ProfileViewModel
import space.thefive.hr.feature.security.SessionsScreen
import space.thefive.hr.feature.security.SessionsUiState
import space.thefive.hr.feature.security.SessionsViewModel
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
    pushId: String? = null,
    pushType: String? = null,
    onPushConsumed: () -> Unit = {},
    initialRoute: NavRoute = NavRoute.ShellHome,
    onOpenUpdateUrl: (String) -> Unit = {},
    onOpenPdfUrl: (String) -> Unit = onOpenUpdateUrl,
    onDismissUpdate: (Int) -> Unit = {},
    authViewModel: AuthViewModel? = null,
    homeViewModel: HomeViewModel? = null,
    profileViewModel: ProfileViewModel? = null,
    sessionsViewModel: SessionsViewModel? = null,
    notificationsViewModel: NotificationsViewModel? = null,
    attendanceViewModel: AttendanceViewModel? = null,
    leaveViewModel: LeaveViewModel? = null,
    payslipsViewModel: PayslipsViewModel? = null,
    peopleDocumentsViewModel: PeopleDocumentsViewModel? = null,
    undoController: UndoController? = null,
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

    // Deep-link push notification taps directly into Legacy(section) or Notifications.
    LaunchedEffect(pushArea, pushId, pushType) {
        if (!pushArea.isNullOrBlank()) {
            val target: NavRoute = when {
                pushArea.equals("leave", ignoreCase = true) ||
                    pushArea.equals("leaves", ignoreCase = true) -> {
                    leaveViewModel?.loadLeave()
                    NavRoute.Leave
                }
                pushArea.equals("payslip", ignoreCase = true) ||
                    pushArea.equals("payslips", ignoreCase = true) ||
                    pushArea.equals("payroll", ignoreCase = true) -> {
                    payslipsViewModel?.loadPayslips()
                    NavRoute.Payslips
                }
                pushArea.equals("people", ignoreCase = true) ||
                    pushArea.equals("directory", ignoreCase = true) -> {
                    peopleDocumentsViewModel?.selectTab(PeopleDocumentsTab.Directory)
                    NavRoute.People
                }
                pushArea.equals("documents", ignoreCase = true) ||
                    pushArea.equals("document", ignoreCase = true) -> {
                    peopleDocumentsViewModel?.selectTab(PeopleDocumentsTab.Documents)
                    NavRoute.Documents
                }
                else -> NavRoute.Legacy(section = pushArea)
            }
            if (backStack.lastOrNull() != target) {
                backStack.add(target)
            }
        } else if (!pushType.isNullOrBlank() || !pushId.isNullOrBlank()) {
            val target: NavRoute = when (val routed = DeepLinkRouter.route(id = pushId, type = pushType)) {
                PushTarget.Notifications -> {
                    notificationsViewModel?.loadNotifications()
                    NavRoute.Notifications
                }
                is PushTarget.Legacy -> {
                    when {
                        routed.section.equals("leave", ignoreCase = true) -> {
                            leaveViewModel?.loadLeave()
                            NavRoute.Leave
                        }
                        routed.section.equals("payslips", ignoreCase = true) ||
                            routed.section.equals("payroll", ignoreCase = true) -> {
                            payslipsViewModel?.loadPayslips()
                            NavRoute.Payslips
                        }
                        routed.section.equals("people", ignoreCase = true) ||
                            routed.section.equals("directory", ignoreCase = true) -> {
                            peopleDocumentsViewModel?.selectTab(PeopleDocumentsTab.Directory)
                            NavRoute.People
                        }
                        routed.section.equals("documents", ignoreCase = true) ||
                            routed.section.equals("document", ignoreCase = true) -> {
                            peopleDocumentsViewModel?.selectTab(PeopleDocumentsTab.Documents)
                            NavRoute.Documents
                        }
                        else -> NavRoute.Legacy(section = routed.section)
                    }
                }
            }
            if (backStack.lastOrNull() != target) {
                backStack.add(target)
            }
            onPushConsumed()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                        onOpenHome = {
                            homeViewModel?.loadHome()
                            backStack.add(NavRoute.Home)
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
                entry<NavRoute.Home> {
                    val homeState = if (homeViewModel != null) {
                        val collected by homeViewModel.uiState.collectAsStateWithLifecycle()
                        collected
                    } else {
                        HomeUiState.Empty()
                    }
                    HomeScreen(
                        state = homeState,
                        onRetry = { homeViewModel?.loadHome() },
                        onOpenProfile = {
                            profileViewModel?.loadProfile()
                            backStack.add(NavRoute.Profile)
                        },
                        onOpenSessions = {
                            sessionsViewModel?.loadSessions()
                            backStack.add(NavRoute.Sessions)
                        },
                        onOpenAttendance = {
                            attendanceViewModel?.loadAttendance()
                            backStack.add(NavRoute.Attendance)
                        },
                        onOpenRequests = {
                            backStack.add(NavRoute.Legacy(section = "requests"))
                        },
                        onOpenLegacy = {
                            backStack.add(NavRoute.Legacy(section = null))
                        },
                        onToggleLanguage = onToggleLanguage,
                        onOpenNotifications = {
                            notificationsViewModel?.loadNotifications()
                            backStack.add(NavRoute.Notifications)
                        },
                        onOpenLeave = {
                            leaveViewModel?.loadLeave()
                            backStack.add(NavRoute.Leave)
                        },
                        onOpenPayslips = {
                            payslipsViewModel?.loadPayslips()
                            backStack.add(NavRoute.Payslips)
                        },
                        onOpenPeople = {
                            peopleDocumentsViewModel?.selectTab(PeopleDocumentsTab.Directory)
                            backStack.add(NavRoute.People)
                        },
                    )
                }
                entry<NavRoute.Profile> {
                    val profileState = if (profileViewModel != null) {
                        val collected by profileViewModel.uiState.collectAsStateWithLifecycle()
                        collected
                    } else {
                        ProfileUiState(isLoading = false)
                    }
                    ProfileScreen(
                        state = profileState,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            } else {
                                backStack.add(NavRoute.Home)
                            }
                        },
                        onRetry = { profileViewModel?.loadProfile() },
                        onPhoneChanged = { profileViewModel?.onPhoneChanged(it) },
                        onEmergencyNameChanged = { profileViewModel?.onEmergencyNameChanged(it) },
                        onEmergencyPhoneChanged = { profileViewModel?.onEmergencyPhoneChanged(it) },
                        onSave = { profileViewModel?.saveProfile() },
                        onToggleLanguage = {
                            profileViewModel?.toggleLanguage() ?: onToggleLanguage()
                        },
                        onAvatarUploadClicked = { profileViewModel?.onAvatarUploadClicked() },
                    )
                }
                entry<NavRoute.Sessions> {
                    val sessionsState = if (sessionsViewModel != null) {
                        val collected by sessionsViewModel.uiState.collectAsStateWithLifecycle()
                        collected
                    } else {
                        SessionsUiState(isLoading = false)
                    }
                    SessionsScreen(
                        state = sessionsState,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            } else {
                                backStack.add(NavRoute.Home)
                            }
                        },
                        onRetry = { sessionsViewModel?.loadSessions() },
                        onRevokeSession = { sessionsViewModel?.revokeSession(it) },
                        onRequestSignOutAll = { sessionsViewModel?.requestSignOutAllConfirmation() },
                        onDismissSignOutAll = { sessionsViewModel?.dismissSignOutAllConfirmation() },
                        onConfirmSignOutAll = { sessionsViewModel?.signOutAllOtherSessions() },
                    )
                }
                entry<NavRoute.Notifications> {
                    val notificationsState = if (notificationsViewModel != null) {
                        val collected by notificationsViewModel.uiState.collectAsStateWithLifecycle()
                        collected
                    } else {
                        NotificationsUiState(isLoading = false)
                    }
                    LaunchedEffect(notificationsState.pendingTarget) {
                        val pending = notificationsState.pendingTarget ?: return@LaunchedEffect
                        when (pending) {
                            PushTarget.Notifications -> Unit
                            is PushTarget.Legacy -> {
                                val dest: NavRoute = when {
                                    pending.section.equals("leave", ignoreCase = true) -> {
                                        leaveViewModel?.loadLeave()
                                        NavRoute.Leave
                                    }
                                    pending.section.equals("payslips", ignoreCase = true) ||
                                        pending.section.equals("payroll", ignoreCase = true) -> {
                                        payslipsViewModel?.loadPayslips()
                                        NavRoute.Payslips
                                    }
                                    pending.section.equals("people", ignoreCase = true) ||
                                        pending.section.equals("directory", ignoreCase = true) -> {
                                        peopleDocumentsViewModel?.selectTab(PeopleDocumentsTab.Directory)
                                        NavRoute.People
                                    }
                                    pending.section.equals("documents", ignoreCase = true) ||
                                        pending.section.equals("document", ignoreCase = true) -> {
                                        peopleDocumentsViewModel?.selectTab(PeopleDocumentsTab.Documents)
                                        NavRoute.Documents
                                    }
                                    else -> NavRoute.Legacy(section = pending.section)
                                }
                                if (backStack.lastOrNull() != dest) {
                                    backStack.add(dest)
                                }
                            }
                        }
                        notificationsViewModel?.consumeTarget()
                    }
                    NotificationsScreen(
                        state = notificationsState,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            } else {
                                backStack.add(NavRoute.Home)
                            }
                        },
                        onRetry = { notificationsViewModel?.loadNotifications() },
                        onSelectFilter = { notificationsViewModel?.selectFilter(it) },
                        onNotificationClick = { notificationsViewModel?.onNotificationClicked(it) },
                        onMarkAllRead = { notificationsViewModel?.markAllRead() },
                    )
                }
                entry<NavRoute.Attendance> {
                    val attendanceState = if (attendanceViewModel != null) {
                        val collected by attendanceViewModel.uiState.collectAsStateWithLifecycle()
                        collected
                    } else {
                        AttendanceUiState(isLoading = false)
                    }
                    AttendanceScreen(
                        state = attendanceState,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            } else {
                                backStack.add(NavRoute.Home)
                            }
                        },
                        onRetry = { attendanceViewModel?.loadAttendance() },
                        onStartCheckin = { action -> attendanceViewModel?.startCheckinAttempt(action = action) },
                        onCommitCheckin = { attendanceViewModel?.commitCheckinAttempt() },
                        onRefuseBiometricConsent = { attendanceViewModel?.recordBiometricConsentRefusal() },
                        onCancelAttempt = { attendanceViewModel?.cancelActiveAttempt() },
                        onDayClick = { date -> attendanceViewModel?.loadDayDetail(date) },
                        onDismissDayDetail = { attendanceViewModel?.dismissDayDetail() },
                        onOpenCorrectionDialog = { date -> attendanceViewModel?.openCorrectionDialog(date) },
                        onDismissCorrectionDialog = { attendanceViewModel?.dismissCorrectionDialog() },
                        onCorrectionDateChanged = { attendanceViewModel?.onCorrectionDateChanged(it) },
                        onCorrectionTypeChanged = { attendanceViewModel?.onCorrectionTypeChanged(it) },
                        onCorrectionTimeChanged = { attendanceViewModel?.onCorrectionTimeChanged(it) },
                        onCorrectionReasonChanged = { attendanceViewModel?.onCorrectionReasonChanged(it) },
                        onSubmitCorrection = { attendanceViewModel?.submitCorrection() },
                    )
                }
                entry<NavRoute.Leave> {
                    val leaveState = if (leaveViewModel != null) {
                        val collected by leaveViewModel.uiState.collectAsStateWithLifecycle()
                        collected
                    } else {
                        LeaveUiState(isLoading = false)
                    }
                    LeaveScreen(
                        state = leaveState,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            } else {
                                backStack.add(NavRoute.Home)
                            }
                        },
                        onRetry = { leaveViewModel?.loadLeave() },
                        onSelectScope = { leaveViewModel?.selectScope(it) },
                        onSelectStatusFilter = { leaveViewModel?.selectStatusFilter(it) },
                        onOpenRequestDialog = { leaveViewModel?.openRequestDialog() },
                        onDismissRequestDialog = { leaveViewModel?.dismissRequestDialog() },
                        onFormTypeChanged = { leaveViewModel?.onFormTypeChanged(it) },
                        onFormFromDateChanged = { leaveViewModel?.onFormFromDateChanged(it) },
                        onFormToDateChanged = { leaveViewModel?.onFormToDateChanged(it) },
                        onFormReasonChanged = { leaveViewModel?.onFormReasonChanged(it) },
                        onSubmitLeaveRequest = { leaveViewModel?.submitLeaveRequest() },
                        onRequestClick = { leaveViewModel?.openRequestDetail(it) },
                        onDismissRequestDetail = { leaveViewModel?.dismissRequestDetail() },
                        onCancelLeaveRequest = { leaveViewModel?.cancelLeaveRequest(it) },
                        onOpenDecisionSheet = { leaveViewModel?.openDecisionSheet(it) },
                        onDismissDecisionSheet = { leaveViewModel?.dismissDecisionSheet() },
                        onDecisionNoteChanged = { leaveViewModel?.onDecisionNoteChanged(it) },
                        onSubmitDecision = { id, decision -> leaveViewModel?.submitDecision(id, decision) },
                        onOpenRequestAccessDialog = { leaveViewModel?.openRequestAccessDialog() },
                        onDismissRequestAccessDialog = { leaveViewModel?.dismissRequestAccessDialog() },
                        onSubmitAccessRequest = { leaveViewModel?.submitTeamAccessRequest(it) },
                    )
                }
                entry<NavRoute.Payslips> {
                    val payslipsState = if (payslipsViewModel != null) {
                        val collected by payslipsViewModel.uiState.collectAsStateWithLifecycle()
                        collected
                    } else {
                        PayslipsUiState(isLoading = false)
                    }
                    PayslipsScreen(
                        state = payslipsState,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            } else {
                                backStack.add(NavRoute.Home)
                            }
                        },
                        onRetry = { payslipsViewModel?.loadPayslips() },
                        onSelectYear = { payslipsViewModel?.selectYear(it) },
                        onPayslipClick = { payslipsViewModel?.openPayslipDetail(it) },
                        onDismissDetail = { payslipsViewModel?.dismissPayslipDetail() },
                        onRequestPdf = { payslipsViewModel?.requestPdfUrl(it) },
                        onOpenPdfUrl = onOpenPdfUrl,
                        onPdfUrlConsumed = { payslipsViewModel?.consumePendingPdfUrl() },
                        onOpenRequestAccessDialog = { payslipsViewModel?.openRequestAccessDialog() },
                        onDismissRequestAccessDialog = { payslipsViewModel?.dismissRequestAccessDialog() },
                        onSubmitAccessRequest = { payslipsViewModel?.submitAccessRequest(it) },
                    )
                }
                entry<NavRoute.People> {
                    val peopleState = if (peopleDocumentsViewModel != null) {
                        val collected by peopleDocumentsViewModel.uiState.collectAsStateWithLifecycle()
                        collected
                    } else {
                        PeopleDocumentsUiState(isLoading = false)
                    }
                    PeopleDocumentsScreen(
                        state = peopleState,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            } else {
                                backStack.add(NavRoute.Home)
                            }
                        },
                        onRetry = { peopleDocumentsViewModel?.retry() },
                        onSelectTab = { peopleDocumentsViewModel?.selectTab(it) },
                        onSearchQueryChanged = { peopleDocumentsViewModel?.onSearchQueryChanged(it) },
                        onSubmitSearch = { peopleDocumentsViewModel?.submitSearch() },
                        onPersonClick = { peopleDocumentsViewModel?.openPersonDetail(it) },
                        onDismissDetail = { peopleDocumentsViewModel?.dismissPersonDetail() },
                        onOpenEditSheet = { peopleDocumentsViewModel?.openEditSheet() },
                        onDismissEditSheet = { peopleDocumentsViewModel?.dismissEditSheet() },
                        onEditFullNameChanged = { peopleDocumentsViewModel?.onEditFullNameChanged(it) },
                        onEditJobTitleChanged = { peopleDocumentsViewModel?.onEditJobTitleChanged(it) },
                        onEditDepartmentChanged = { peopleDocumentsViewModel?.onEditDepartmentChanged(it) },
                        onEditPhoneChanged = { peopleDocumentsViewModel?.onEditPhoneChanged(it) },
                        onSavePersonEdits = { peopleDocumentsViewModel?.savePersonEdits() },
                        onRequestDownload = { peopleDocumentsViewModel?.requestDocumentDownload(it) },
                        onOpenDownloadUrl = onOpenPdfUrl,
                        onDownloadUrlConsumed = { peopleDocumentsViewModel?.consumePendingDownloadUrl() },
                        onOpenRequestAccessDialog = { peopleDocumentsViewModel?.openRequestAccessDialog() },
                        onDismissRequestAccessDialog = { peopleDocumentsViewModel?.dismissRequestAccessDialog() },
                        onSubmitAccessRequest = { peopleDocumentsViewModel?.submitAccessRequest(it) },
                    )
                }
                entry<NavRoute.Documents> {
                    val peopleState = if (peopleDocumentsViewModel != null) {
                        val collected by peopleDocumentsViewModel.uiState.collectAsStateWithLifecycle()
                        collected
                    } else {
                        PeopleDocumentsUiState(
                            activeTab = PeopleDocumentsTab.Documents,
                            isLoading = false,
                        )
                    }
                    PeopleDocumentsScreen(
                        state = peopleState,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            } else {
                                backStack.add(NavRoute.Home)
                            }
                        },
                        onRetry = { peopleDocumentsViewModel?.retry() },
                        onSelectTab = { peopleDocumentsViewModel?.selectTab(it) },
                        onSearchQueryChanged = { peopleDocumentsViewModel?.onSearchQueryChanged(it) },
                        onSubmitSearch = { peopleDocumentsViewModel?.submitSearch() },
                        onPersonClick = { peopleDocumentsViewModel?.openPersonDetail(it) },
                        onDismissDetail = { peopleDocumentsViewModel?.dismissPersonDetail() },
                        onOpenEditSheet = { peopleDocumentsViewModel?.openEditSheet() },
                        onDismissEditSheet = { peopleDocumentsViewModel?.dismissEditSheet() },
                        onEditFullNameChanged = { peopleDocumentsViewModel?.onEditFullNameChanged(it) },
                        onEditJobTitleChanged = { peopleDocumentsViewModel?.onEditJobTitleChanged(it) },
                        onEditDepartmentChanged = { peopleDocumentsViewModel?.onEditDepartmentChanged(it) },
                        onEditPhoneChanged = { peopleDocumentsViewModel?.onEditPhoneChanged(it) },
                        onSavePersonEdits = { peopleDocumentsViewModel?.savePersonEdits() },
                        onRequestDownload = { peopleDocumentsViewModel?.requestDocumentDownload(it) },
                        onOpenDownloadUrl = onOpenPdfUrl,
                        onDownloadUrlConsumed = { peopleDocumentsViewModel?.consumePendingDownloadUrl() },
                        onOpenRequestAccessDialog = { peopleDocumentsViewModel?.openRequestAccessDialog() },
                        onDismissRequestAccessDialog = { peopleDocumentsViewModel?.dismissRequestAccessDialog() },
                        onSubmitAccessRequest = { peopleDocumentsViewModel?.submitAccessRequest(it) },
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
        if (undoController != null) {
            UndoToastHost(
                controller = undoController,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
