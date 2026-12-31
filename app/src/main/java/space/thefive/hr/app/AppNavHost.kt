package space.thefive.hr.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.context.GlobalContext
import space.thefive.hr.R
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.core.network.FiveOfflineBanner
import space.thefive.hr.core.network.rememberIsOffline
import space.thefive.hr.core.push.DeepLinkRouter
import space.thefive.hr.core.push.PushTarget
import space.thefive.hr.core.settings.AppLockPreferencesStore
import space.thefive.hr.core.ui.UndoController
import space.thefive.hr.core.ui.UndoToastHost
import space.thefive.hr.feature.security.AppLockMode
import space.thefive.hr.feature.security.AppLockScreen
import space.thefive.hr.feature.security.PinSecurityScreen
import space.thefive.hr.feature.approvals.ApprovalsScreen
import space.thefive.hr.feature.approvals.ApprovalsUiState
import space.thefive.hr.feature.approvals.ApprovalsViewModel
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
import space.thefive.hr.feature.billing.BillingScreen
import space.thefive.hr.feature.billing.BillingUiState
import space.thefive.hr.feature.billing.BillingViewModel
import space.thefive.hr.feature.company.CompanyScreen
import space.thefive.hr.feature.company.CompanySectionTab
import space.thefive.hr.feature.company.CompanyUiState
import space.thefive.hr.feature.company.CompanyViewModel
import space.thefive.hr.feature.dina.DinaScreen
import space.thefive.hr.feature.dina.DinaUiState
import space.thefive.hr.feature.dina.DinaViewModel
import space.thefive.hr.feature.gate.ForceUpdateGateScreen
import space.thefive.hr.feature.gate.MaintenanceGateScreen
import space.thefive.hr.feature.hiring.HiringScreen
import space.thefive.hr.feature.hiring.HiringSectionTab
import space.thefive.hr.feature.hiring.HiringUiState
import space.thefive.hr.feature.hiring.HiringViewModel
import space.thefive.hr.feature.hiring.SharedCvAttachment
import space.thefive.hr.feature.home.HomePersonalReminder
import space.thefive.hr.feature.home.HomeScreen
import space.thefive.hr.feature.home.HomeUiState
import space.thefive.hr.feature.home.HomeViewModel
import space.thefive.hr.feature.leave.LeaveScreen
import space.thefive.hr.feature.leave.LeaveUiState
import space.thefive.hr.feature.leave.LeaveViewModel
import space.thefive.hr.feature.notifications.NotificationsScreen
import space.thefive.hr.feature.notifications.NotificationsUiState
import space.thefive.hr.feature.notifications.NotificationsViewModel
import space.thefive.hr.feature.payroll.PayrollHubScreen
import space.thefive.hr.feature.payroll.PayrollHubUiState
import space.thefive.hr.feature.payroll.PayrollHubViewModel
import space.thefive.hr.feature.payroll.PayslipsScreen
import space.thefive.hr.feature.payroll.PayslipsUiState
import space.thefive.hr.feature.payroll.PayslipsViewModel
import space.thefive.hr.feature.payroll.SalaryCalculatorScreen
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
import space.thefive.hr.feature.shell.FiveAppProduct
import space.thefive.hr.feature.shell.FiveAppSpaceLogic
import space.thefive.hr.feature.shell.FiveHrRole
import space.thefive.hr.feature.shell.FiveRootTab
import space.thefive.hr.feature.shell.MoreHubScreen
import space.thefive.hr.feature.shell.ProfileHubScreen
import space.thefive.hr.feature.shell.ShellScreen
import space.thefive.hr.feature.shell.ShellUiState
import space.thefive.hr.ui.components.FiveGlobalSearchSheet
import space.thefive.hr.ui.components.FiveHrRoleBottomBar
import space.thefive.hr.ui.components.QuickSearchShortcut
import space.thefive.hr.ui.components.fiveHrStringResource
import space.thefive.hr.ui.theme.FiveHrPalette

/**
 * Optional per-route ViewModel factories used by tests when overriding Koin-resolved
 * route-scoped ViewModels inside [AppNavHost].
 */
data class AppNavDependencies(
    val homeViewModel: (() -> HomeViewModel)? = null,
    val profileViewModel: (() -> ProfileViewModel)? = null,
    val sessionsViewModel: (() -> SessionsViewModel)? = null,
    val notificationsViewModel: (() -> NotificationsViewModel)? = null,
    val attendanceViewModel: (() -> AttendanceViewModel)? = null,
    val leaveViewModel: (() -> LeaveViewModel)? = null,
    val payslipsViewModel: (() -> PayslipsViewModel)? = null,
    val payrollHubViewModel: (() -> PayrollHubViewModel)? = null,
    val peopleDocumentsViewModel: (() -> PeopleDocumentsViewModel)? = null,
    val approvalsViewModel: (() -> ApprovalsViewModel)? = null,
    val dinaViewModel: (() -> DinaViewModel)? = null,
    val hiringViewModel: (() -> HiringViewModel)? = null,
    val companyViewModel: (() -> CompanyViewModel)? = null,
    val billingViewModel: (() -> BillingViewModel)? = null,
    val appLockStore: AppLockPreferencesStore? = null,
)

/**
 * Activity-retained [ViewModelStoreOwner] hosting Navigation 3's entry ViewModelStores
 * for the current authenticated session. Resetting it on sign-out or session expiry clears
 * all route-scoped ViewModels immediately so zero HR data leaks across users.
 */
internal class SessionViewModelStoreOwner : ViewModel(), ViewModelStoreOwner {
    private var store = ViewModelStore()

    override val viewModelStore: ViewModelStore
        get() = store

    fun resetSessionStore() {
        store.clear()
        store = ViewModelStore()
    }

    override fun onCleared() {
        store.clear()
    }
}

/**
 * Root Navigation 3 host backed by [rememberNavBackStack] so route state survives
 * rotation and process death. Route-scoped ViewModels are resolved lazily per `NavEntry`
 * using Navigation 3's [rememberViewModelStoreNavEntryDecorator] and cleared on pop or
 * session boundary reset.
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
    deepLinkUri: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    sharedCvAttachment: SharedCvAttachment? = null,
    onSharedCvConsumed: () -> Unit = {},
    onReadSharedCvBytes: suspend (String) -> Result<ByteArray> = {
        Result.failure(IllegalStateException("Shared file reader unavailable"))
    },
    initialRoute: NavRoute = NavRoute.ShellHome,
    onOpenUpdateUrl: (String) -> Unit = {},
    onLaunchAppUpdate: ((AppGateDecision) -> Unit)? = null,
    onOpenPdfUrl: (String) -> Unit = onOpenUpdateUrl,
    onOpenPdfBytes: (String, ByteArray) -> Unit = { _, _ -> },
    onDismissUpdate: (Int) -> Unit = {},
    authViewModel: AuthViewModel? = null,
    sessionExpiredEvents: Flow<Unit>? = authViewModel?.sessionExpiredEvents,
    dependencies: AppNavDependencies = AppNavDependencies(),
    undoController: UndoController? = null,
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
                onOpenUpdate = {
                    if (onLaunchAppUpdate != null) {
                        onLaunchAppUpdate(gate)
                    } else {
                        onOpenUpdateUrl(gate.updateUrl)
                    }
                },
                onToggleLanguage = onToggleLanguage,
            )
            return
        }
        is AppGateDecision.RecommendedUpdate,
        AppGateDecision.Allowed,
        -> Unit
    }

    val backStack = rememberNavBackStack(initialRoute)
    val sessionStoreOwner: SessionViewModelStoreOwner = viewModel { SessionViewModelStoreOwner() }
    var sessionEpoch by rememberSaveable { mutableIntStateOf(0) }
    var activeSpaceId by rememberSaveable { mutableStateOf(FiveAppProduct.HR.id) }
    val activeSpace = if (activeSpaceId == FiveAppProduct.MY_SPACE.id) {
        FiveAppProduct.MY_SPACE
    } else {
        FiveAppProduct.HR
    }
    var homeBaseRole by rememberSaveable { mutableStateOf(FiveHrRole.HR.name) }
    var homeViewerName by rememberSaveable { mutableStateOf("") }
    var homeViewerRoleLabel by rememberSaveable { mutableStateOf("") }
    var homeCompanyName by rememberSaveable { mutableStateOf("") }
    var homePendingApprovals by rememberSaveable { mutableIntStateOf(0) }
    var pendingHiringTab by remember { mutableStateOf<HiringSectionTab?>(null) }
    var pendingCompanyTab by remember { mutableStateOf<CompanySectionTab?>(null) }
    var pendingCompanyOpsCategory by remember { mutableStateOf<String?>(null) }
    var pendingCompanySearchQuery by remember { mutableStateOf<String?>(null) }
    var pendingDinaPrompt by remember { mutableStateOf<String?>(null) }
    var showPersistentSearchSheet by remember { mutableStateOf(false) }

    val appLockScope = rememberCoroutineScope()
    val resolvedAppLockStore = remember(dependencies.appLockStore) {
        dependencies.appLockStore ?: GlobalContext.getOrNull()?.getOrNull<AppLockPreferencesStore>()
    }
    var appLockEnabled by remember { mutableStateOf(false) }
    var biometricEnabled by remember { mutableStateOf(false) }
    var autoLockMinutes by remember { mutableIntStateOf(0) }
    var notifiedSoonProducts by remember { mutableStateOf<Set<String>>(emptySet()) }
    var avatarColorIndex by remember { mutableIntStateOf(0) }
    var homeShortcutsCsv by remember { mutableStateOf<String?>(null) }
    var personalReminders by remember { mutableStateOf<List<HomePersonalReminder>>(emptyList()) }
    var appLockUnlocked by rememberSaveable { mutableStateOf(false) }
    var appLockOverlayMode by rememberSaveable { mutableStateOf<String?>(null) }
    var appLockError by remember { mutableStateOf<String?>(null) }
    var backgroundedAtMs by rememberSaveable { mutableLongStateOf(0L) }
    val isOffline = rememberIsOffline()

    LaunchedEffect(resolvedAppLockStore) {
        if (resolvedAppLockStore != null) {
            launch {
                resolvedAppLockStore.isLockEnabled.collect { enabled ->
                    appLockEnabled = enabled
                    if (!enabled) {
                        appLockUnlocked = false
                        appLockError = null
                    }
                }
            }
            launch {
                resolvedAppLockStore.biometricEnabled.collect { biometricEnabled = it }
            }
            launch {
                resolvedAppLockStore.autoLockMinutes.collect { autoLockMinutes = it }
            }
            launch {
                resolvedAppLockStore.activeSpaceId.collect { saved ->
                    if (saved == FiveAppProduct.HR.id || saved == FiveAppProduct.MY_SPACE.id) {
                        activeSpaceId = saved
                    }
                }
            }
            launch {
                resolvedAppLockStore.notifiedSoonProducts.collect { notifiedSoonProducts = it }
            }
            launch {
                resolvedAppLockStore.profileAvatarColorIndex.collect { avatarColorIndex = it }
            }
            launch {
                resolvedAppLockStore.homeShortcutsCsv.collect { homeShortcutsCsv = it }
            }
            launch {
                resolvedAppLockStore.personalReminders.collect { rawSet ->
                    personalReminders = rawSet.mapNotNull { HomePersonalReminder.decode(it) }
                }
            }
        }
    }

    // Background auto-lock observer (`profile.js` `mylock` timeout: Every time / 1m / 5m)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, appLockEnabled, autoLockMinutes) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (appLockEnabled) {
                        backgroundedAtMs = System.currentTimeMillis()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (appLockEnabled && appLockUnlocked && backgroundedAtMs > 0L) {
                        val elapsedMs = System.currentTimeMillis() - backgroundedAtMs
                        val thresholdMs = autoLockMinutes * 60_000L
                        if (elapsedMs >= thresholdMs) {
                            appLockUnlocked = false
                        }
                        backgroundedAtMs = 0L
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val authState = if (authViewModel != null) {
        val collected by authViewModel.uiState.collectAsStateWithLifecycle()
        collected
    } else {
        AuthUiState()
    }

    if (sessionExpiredEvents != null) {
        LaunchedEffect(sessionExpiredEvents) {
            sessionExpiredEvents.collect {
                sessionStoreOwner.resetSessionStore()
                sessionEpoch += 1
                activeSpaceId = FiveAppProduct.HR.id
                appLockUnlocked = false
                appLockOverlayMode = null
                appLockScope.launch { resolvedAppLockStore?.disableLock() }
                backStack.clear()
                backStack.add(NavRoute.SignIn)
                authViewModel?.onSessionExpired()
                onPushConsumed()
                onDeepLinkConsumed()
            }
        }
    }

    LaunchedEffect(authState.nextDestination) {
        val dest = authState.nextDestination ?: return@LaunchedEffect
        val target: NavRoute = when (dest) {
            AuthDestination.Home -> NavRoute.Home
            AuthDestination.ShellHome -> NavRoute.ShellHome
            AuthDestination.MfaChallenge -> NavRoute.MfaChallenge
            AuthDestination.TermsAccept -> NavRoute.TermsAccept
            AuthDestination.AccountDeletion -> NavRoute.AccountDeletion
            AuthDestination.SignIn -> NavRoute.SignIn
        }
        if (dest == AuthDestination.SignIn) {
            sessionStoreOwner.resetSessionStore()
            sessionEpoch += 1
            activeSpaceId = FiveAppProduct.HR.id
            appLockUnlocked = false
            appLockOverlayMode = null
            appLockScope.launch { resolvedAppLockStore?.disableLock() }
        }
        backStack.clear()
        backStack.add(target)
        authViewModel?.consumeDestination()
    }

    val currentTopRoute = backStack.lastOrNull()
    val canHandlePush = currentTopRoute != null && !isAuthOrLaunchRoute(currentTopRoute)

    // Deep-link push notification taps and verified App Links directly into native routes once past auth.
    LaunchedEffect(pushArea, pushId, pushType, deepLinkUri, canHandlePush) {
        if (!canHandlePush) return@LaunchedEffect
        if (!deepLinkUri.isNullOrBlank()) {
            val parsed = DeepLinkRouter.routeUri(deepLinkUri)
            if (parsed != null) {
                if (parsed == PushTarget.AccountDeletion) {
                    authViewModel?.loadAccountDeletionState()
                }
                val target = parsed.toNavRoute()
                if (backStack.lastOrNull() != target) {
                    backStack.add(target)
                }
            }
            onDeepLinkConsumed()
        } else if (!pushArea.isNullOrBlank()) {
            val target = legacyAreaToPushTarget(pushArea).toNavRoute()
            if (backStack.lastOrNull() != target) {
                backStack.add(target)
            }
            onPushConsumed()
        } else if (!pushType.isNullOrBlank() || !pushId.isNullOrBlank()) {
            val target = DeepLinkRouter.route(id = pushId, type = pushType).toNavRoute()
            if (backStack.lastOrNull() != target) {
                backStack.add(target)
            }
            onPushConsumed()
        }
    }

    val resolvedBaseRole = runCatching { FiveHrRole.valueOf(homeBaseRole) }.getOrDefault(FiveHrRole.HR)
    val effectiveShellRole = FiveAppSpaceLogic.effectiveRole(
        baseRole = resolvedBaseRole,
        activeSpace = activeSpace,
    )
    val shellTabs = FiveAppSpaceLogic.tabsForRole(effectiveShellRole)
    val activeRootTab: FiveRootTab? = when (currentTopRoute) {
        NavRoute.Home -> FiveRootTab.HOME
        NavRoute.People -> if (FiveRootTab.TEAM in shellTabs) FiveRootTab.TEAM else FiveRootTab.PEOPLE
        NavRoute.Hiring -> when {
            pendingHiringTab == HiringSectionTab.Interviews && FiveRootTab.INTERVIEWS in shellTabs -> FiveRootTab.INTERVIEWS
            FiveRootTab.CANDIDATES in shellTabs && FiveRootTab.HIRING !in shellTabs -> FiveRootTab.CANDIDATES
            else -> FiveRootTab.HIRING
        }
        NavRoute.PayrollHub -> FiveRootTab.PAYROLL
        NavRoute.Payslips -> FiveRootTab.PAY
        NavRoute.Attendance -> FiveRootTab.ATTENDANCE
        NavRoute.Leave -> FiveRootTab.LEAVE
        NavRoute.Company -> if (FiveRootTab.REPORTS in shellTabs) FiveRootTab.REPORTS else null
        NavRoute.MoreHub -> if (FiveRootTab.ME in shellTabs) FiveRootTab.ME else FiveRootTab.MORE
        else -> null
    }
    val shellTabBadges = buildMap {
        if (homePendingApprovals > 0) {
            put(FiveRootTab.HOME, homePendingApprovals)
            put(FiveRootTab.MORE, homePendingApprovals)
        }
    }

    val navigateToRootRoute: (NavRoute) -> Unit = { target ->
        if (backStack.lastOrNull() != target) {
            if (target == NavRoute.Home) {
                backStack.clear()
                backStack.add(NavRoute.Home)
            } else {
                // Keep Home as root so hardware Back always returns cleanly to Home
                while (backStack.size > 1) {
                    backStack.removeAt(backStack.lastIndex)
                }
                if (backStack.firstOrNull() != NavRoute.Home) {
                    backStack.clear()
                    backStack.add(NavRoute.Home)
                }
                backStack.add(target)
            }
        }
    }

    val selectShellTab: (FiveRootTab) -> Unit = { tab ->
        when (tab) {
            FiveRootTab.HOME -> navigateToRootRoute(NavRoute.Home)
            FiveRootTab.PEOPLE, FiveRootTab.TEAM -> navigateToRootRoute(NavRoute.People)
            FiveRootTab.HIRING -> {
                pendingHiringTab = HiringSectionTab.Roles
                navigateToRootRoute(NavRoute.Hiring)
            }
            FiveRootTab.CANDIDATES -> {
                pendingHiringTab = HiringSectionTab.Pipeline
                navigateToRootRoute(NavRoute.Hiring)
            }
            FiveRootTab.INTERVIEWS -> {
                pendingHiringTab = HiringSectionTab.Interviews
                navigateToRootRoute(NavRoute.Hiring)
            }
            FiveRootTab.PAYROLL -> navigateToRootRoute(NavRoute.PayrollHub)
            FiveRootTab.PAY -> navigateToRootRoute(NavRoute.Payslips)
            FiveRootTab.ATTENDANCE -> navigateToRootRoute(NavRoute.Attendance)
            FiveRootTab.LEAVE -> navigateToRootRoute(NavRoute.Leave)
            FiveRootTab.REPORTS -> {
                pendingCompanyTab = CompanySectionTab.Operations
                pendingCompanyOpsCategory = "reports"
                navigateToRootRoute(NavRoute.Company)
            }
            FiveRootTab.MORE, FiveRootTab.ME -> navigateToRootRoute(NavRoute.MoreHub)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = FiveHrPalette.Page,
            topBar = {
                if (isOffline && canHandlePush) {
                    FiveOfflineBanner()
                }
            },
            bottomBar = {
                if (activeRootTab != null && activeRootTab in shellTabs) {
                    FiveHrRoleBottomBar(
                        tabs = shellTabs,
                        activeTab = activeRootTab,
                        badges = shellTabBadges,
                        onSelectTab = selectShellTab,
                        onLongPressMoreOrMe = { showPersistentSearchSheet = true },
                    )
                }
            },
        ) { shellInnerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = shellInnerPadding.calculateBottomPadding()),
            ) {
                key(sessionEpoch) {
                    NavDisplay(
                        backStack = backStack,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        },
                        entryDecorators = listOf(
                            rememberSaveableStateHolderNavEntryDecorator(),
                            rememberViewModelStoreNavEntryDecorator(viewModelStoreOwner = sessionStoreOwner),
                        ),
                        entryProvider = entryProvider<NavKey> {
                    entry<NavRoute.Launch> {
                        LaunchedEffect(Unit) {
                            authViewModel?.bootstrapSession()
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(FiveHrPalette.Page)
                                .testTag("launch_loading"),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = FiveHrPalette.Brand)
                        }
                    }
                    entry<NavRoute.ShellHome> {
                        val recommendedGate = shellState.gateDecision as? AppGateDecision.RecommendedUpdate
                        ShellScreen(
                            state = shellState,
                            onToggleLanguage = onToggleLanguage,
                            onRetryStatus = onRetryStatus,
                            onOpenHome = {
                                backStack.add(NavRoute.Home)
                            },
                            onOpenSignIn = {
                                backStack.add(NavRoute.SignIn)
                            },
                            onOpenAccountDeletion = {
                                authViewModel?.loadAccountDeletionState()
                                backStack.add(NavRoute.AccountDeletion)
                            },
                            onOpenUpdateUrl = { url ->
                                if (recommendedGate != null && onLaunchAppUpdate != null) {
                                    onLaunchAppUpdate(recommendedGate)
                                } else {
                                    onOpenUpdateUrl(url)
                                }
                            },
                            onDismissUpdate = onDismissUpdate,
                        )
                    }
                    entry<NavRoute.Home> {
                        val homeViewModel = resolveEntryViewModel(dependencies.homeViewModel)
                        LaunchedEffect(homeViewModel) {
                            if (homeViewModel != null && homeViewModel.uiState.value is HomeUiState.Loading) {
                                homeViewModel.loadHome()
                            }
                        }
                        val homeState = if (homeViewModel != null) {
                            val collected by homeViewModel.uiState.collectAsStateWithLifecycle()
                            collected
                        } else {
                            HomeUiState.Empty()
                        }
                        LaunchedEffect(homeState) {
                            when (homeState) {
                                is HomeUiState.Loaded -> {
                                    val viewer = homeState.data.viewer
                                    homeBaseRole = FiveHrRole.fromApiRole(viewer?.role).name
                                    homeViewerName = viewer?.displayName.orEmpty()
                                    homeViewerRoleLabel = viewer?.role.orEmpty()
                                    homeCompanyName = viewer?.companyName.orEmpty()
                                    homePendingApprovals = homeState.data.pendingApprovalsCount
                                }
                                is HomeUiState.Empty -> {
                                    if (!homeState.role.isNullOrBlank()) {
                                        homeBaseRole = FiveHrRole.fromApiRole(homeState.role).name
                                        homeViewerRoleLabel = homeState.role
                                    }
                                    if (!homeState.displayName.isNullOrBlank()) {
                                        homeViewerName = homeState.displayName
                                    }
                                    if (!homeState.companyName.isNullOrBlank()) {
                                        homeCompanyName = homeState.companyName
                                    }
                                }
                                else -> Unit
                            }
                        }
                        val recommendedGate = shellState.gateDecision as? AppGateDecision.RecommendedUpdate
                        val homeRefreshing = if (homeViewModel != null) {
                            val r by homeViewModel.isRefreshing.collectAsStateWithLifecycle()
                            r
                        } else {
                            false
                        }
                        val sharedApprovalsVm = resolveEntryViewModel(dependencies.approvalsViewModel)
                        LaunchedEffect(sharedApprovalsVm, homePendingApprovals) {
                            if (sharedApprovalsVm != null && homePendingApprovals > 0) {
                                val current = sharedApprovalsVm.uiState.value
                                if (current.items.isEmpty() && !current.isLoading) {
                                    sharedApprovalsVm.loadQueue()
                                }
                            }
                        }
                        val homeWaitingItems = if (sharedApprovalsVm != null) {
                            val aq by sharedApprovalsVm.uiState.collectAsStateWithLifecycle()
                            aq.items.filter { it.bucket.equals("needs_you", ignoreCase = true) }
                        } else {
                            emptyList()
                        }
                        HomeScreen(
                            state = homeState,
                            onRetry = { homeViewModel?.loadHome() },
                            isRefreshing = homeRefreshing,
                            onRefresh = {
                                homeViewModel?.loadHome(isRefresh = true)
                                if (homePendingApprovals > 0) {
                                    sharedApprovalsVm?.loadQueue(isRefresh = true)
                                }
                            },
                            waitingItems = homeWaitingItems,
                            onOpenApprovalItem = { item ->
                                sharedApprovalsVm?.openDetail(item)
                                backStack.add(NavRoute.Approvals)
                            },
                            savedShortcutsCsv = homeShortcutsCsv,
                            onSaveShortcutsCsv = { csv ->
                                homeShortcutsCsv = csv
                                appLockScope.launch { resolvedAppLockStore?.setHomeShortcutsCsv(csv) }
                            },
                            personalReminders = personalReminders,
                            onAddPersonalReminder = { rem ->
                                personalReminders = personalReminders + rem
                                appLockScope.launch { resolvedAppLockStore?.addPersonalReminder(rem.encode()) }
                            },
                            onDeletePersonalReminder = { rem ->
                                personalReminders = personalReminders - rem
                                appLockScope.launch { resolvedAppLockStore?.removePersonalReminder(rem.encode()) }
                            },
                            onOpenDocuments = {
                                backStack.add(NavRoute.Documents)
                            },
                            onOpenProfile = {
                                backStack.add(NavRoute.ProfileHub)
                            },
                            onOpenSessions = {
                                backStack.add(NavRoute.Sessions)
                            },
                            onOpenAttendance = {
                                backStack.add(NavRoute.Attendance)
                            },
                            onOpenRequests = {
                                backStack.add(NavRoute.Approvals)
                            },
                            onToggleLanguage = onToggleLanguage,
                            onOpenNotifications = {
                                backStack.add(NavRoute.Notifications)
                            },
                            onOpenLeave = {
                                backStack.add(NavRoute.Leave)
                            },
                            onOpenPayslips = {
                                backStack.add(NavRoute.Payslips)
                            },
                            onOpenPayrollHub = {
                                backStack.add(NavRoute.PayrollHub)
                            },
                            onOpenPeople = {
                                backStack.add(NavRoute.People)
                            },
                            onOpenDina = {
                                backStack.add(NavRoute.Dina)
                            },
                            onOpenHiring = {
                                backStack.add(NavRoute.Hiring)
                            },
                            onOpenHiringCandidates = {
                                pendingHiringTab = HiringSectionTab.Pipeline
                                backStack.add(NavRoute.Hiring)
                            },
                            onOpenHiringInterviews = {
                                pendingHiringTab = HiringSectionTab.Interviews
                                backStack.add(NavRoute.Hiring)
                            },
                            onOpenReports = {
                                pendingCompanyTab = CompanySectionTab.Operations
                                pendingCompanyOpsCategory = "reports"
                                backStack.add(NavRoute.Company)
                            },
                            onOpenCompany = {
                                backStack.add(NavRoute.Company)
                            },
                            onOpenBilling = {
                                backStack.add(NavRoute.Billing)
                            },
                            onOpenAccountDeletion = {
                                authViewModel?.loadAccountDeletionState()
                                backStack.add(NavRoute.AccountDeletion)
                            },
                            onSignOut = {
                                authViewModel?.signOut()
                            },
                            onOpenDiagnostics = null,
                            activeSpace = activeSpace,
                            onSelectSpace = { target ->
                                if (target == FiveAppProduct.HR || target == FiveAppProduct.MY_SPACE) {
                                    activeSpaceId = target.id
                                    appLockScope.launch { resolvedAppLockStore?.setActiveSpaceId(target.id) }
                                }
                            },
                            showBottomBar = false,
                            recommendedUpdate = recommendedGate,
                            onOpenUpdateUrl = { url ->
                                if (recommendedGate != null && onLaunchAppUpdate != null) {
                                    onLaunchAppUpdate(recommendedGate)
                                } else {
                                    onOpenUpdateUrl(url)
                                }
                            },
                            onDismissUpdate = onDismissUpdate,
                            persistedNotifiedSoon = notifiedSoonProducts,
                            onNotifySoon = { product ->
                                appLockScope.launch { resolvedAppLockStore?.markSoonNotified(product.id) }
                            },
                            onOpenMoreHub = { navigateToRootRoute(NavRoute.MoreHub) },
                            onOpenWorkspaceSearchWithQuery = { q ->
                                pendingCompanySearchQuery = q
                                backStack.add(NavRoute.Company)
                            },
                            onAskDinaWithQuery = { q ->
                                pendingDinaPrompt = q
                                backStack.add(NavRoute.Dina)
                            },
                        )
                    }
                    entry<NavRoute.MoreHub> {
                        MoreHubScreen(
                            role = effectiveShellRole,
                            viewerName = homeViewerName,
                            companyName = homeCompanyName,
                            isLockEnabled = appLockEnabled,
                            autoLockMinutes = autoLockMinutes,
                            avatarColorIndex = avatarColorIndex,
                            onOpenProfileHub = { backStack.add(NavRoute.ProfileHub) },
                            onOpenProfileDetails = { backStack.add(NavRoute.Profile) },
                            onOpenSessions = { backStack.add(NavRoute.Sessions) },
                            onOpenPinSecurity = { backStack.add(NavRoute.PinSecurity) },
                            onOpenNotifications = { backStack.add(NavRoute.Notifications) },
                            onOpenAttendance = { backStack.add(NavRoute.Attendance) },
                            onOpenLeave = { backStack.add(NavRoute.Leave) },
                            onOpenPayslips = { backStack.add(NavRoute.Payslips) },
                            onOpenPayrollHub = { backStack.add(NavRoute.PayrollHub) },
                            onOpenSalaryCalculator = { backStack.add(NavRoute.SalaryCalculator) },
                            onOpenPeople = { backStack.add(NavRoute.People) },
                            onOpenDocuments = { backStack.add(NavRoute.Documents) },
                            onOpenApprovals = { backStack.add(NavRoute.Approvals) },
                            onOpenDina = { backStack.add(NavRoute.Dina) },
                            onOpenHiring = { backStack.add(NavRoute.Hiring) },
                            onOpenReports = {
                                pendingCompanyTab = CompanySectionTab.Operations
                                pendingCompanyOpsCategory = "reports"
                                backStack.add(NavRoute.Company)
                            },
                            onOpenCompany = { backStack.add(NavRoute.Company) },
                            onOpenBilling = { backStack.add(NavRoute.Billing) },
                            onOpenAccountDeletion = {
                                authViewModel?.loadAccountDeletionState()
                                backStack.add(NavRoute.AccountDeletion)
                            },
                            onOpenGlobalSearch = { showPersistentSearchSheet = true },
                            onToggleLanguage = onToggleLanguage,
                            onSignOut = { authViewModel?.signOut() },
                            onOpenDiagnostics = null,
                        )
                    }
                    entry<NavRoute.ProfileHub> {
                        ProfileHubScreen(
                            viewerName = homeViewerName,
                            viewerRoleLabel = homeViewerRoleLabel,
                            role = effectiveShellRole,
                            activeSpace = activeSpace,
                            canSwitchSpace = FiveAppSpaceLogic.availableSpaces(resolvedBaseRole).isNotEmpty(),
                            isLockEnabled = appLockEnabled,
                            autoLockMinutes = autoLockMinutes,
                            avatarColorIndex = avatarColorIndex,
                            onSelectAvatarColor = { idx ->
                                avatarColorIndex = idx
                                appLockScope.launch { resolvedAppLockStore?.setProfileAvatarColorIndex(idx) }
                            },
                            onOpenMyDetails = { backStack.add(NavRoute.Profile) },
                            onSwitchSpace = { target ->
                                activeSpaceId = target.id
                                appLockScope.launch { resolvedAppLockStore?.setActiveSpaceId(target.id) }
                                navigateToRootRoute(NavRoute.Home)
                            },
                            onOpenNotifications = { backStack.add(NavRoute.Notifications) },
                            onOpenPinSecurity = { backStack.add(NavRoute.PinSecurity) },
                            onOpenSessions = { backStack.add(NavRoute.Sessions) },
                            onToggleLanguage = onToggleLanguage,
                            onSignOut = { authViewModel?.signOut() },
                            onBack = {
                                if (backStack.size > 1) {
                                    backStack.removeAt(backStack.lastIndex)
                                } else {
                                    backStack.add(NavRoute.Home)
                                }
                            },
                        )
                    }
                    entry<NavRoute.PinSecurity> {
                        PinSecurityScreen(
                            isLockEnabled = appLockEnabled,
                            biometricEnabled = biometricEnabled,
                            autoLockMinutes = autoLockMinutes,
                            onRequestEnablePin = {
                                appLockError = null
                                appLockOverlayMode = AppLockMode.SETUP.name
                            },
                            onRequestDisablePin = {
                                appLockError = null
                                appLockOverlayMode = AppLockMode.VERIFY_DISABLE.name
                            },
                            onRequestChangePin = {
                                appLockError = null
                                appLockOverlayMode = AppLockMode.CHANGE_PIN.name
                            },
                            onToggleBiometric = { enabled ->
                                biometricEnabled = enabled
                                appLockScope.launch { resolvedAppLockStore?.setBiometricEnabled(enabled) }
                            },
                            onSelectAutoLockMinutes = { mins ->
                                autoLockMinutes = mins
                                appLockScope.launch { resolvedAppLockStore?.setAutoLockMinutes(mins) }
                            },
                            onOpenSessions = { backStack.add(NavRoute.Sessions) },
                            onBack = {
                                if (backStack.size > 1) {
                                    backStack.removeAt(backStack.lastIndex)
                                } else {
                                    backStack.add(NavRoute.Home)
                                }
                            },
                        )
                    }
                    entry<NavRoute.Profile> {
                        val profileViewModel = resolveEntryViewModel(dependencies.profileViewModel)
                        LaunchedEffect(profileViewModel) {
                            if (profileViewModel != null &&
                                profileViewModel.uiState.value.isLoading &&
                                profileViewModel.uiState.value.profile == null
                            ) {
                                profileViewModel.loadProfile()
                            }
                        }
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
                            onPreferredNameChanged = { profileViewModel?.onPreferredNameChanged(it) },
                            onHomeAddressChanged = { profileViewModel?.onHomeAddressChanged(it) },
                            onEmergencyRelationshipChanged = { profileViewModel?.onEmergencyRelationshipChanged(it) },
                            onOpenSessions = { backStack.add(NavRoute.Sessions) },
                            isAppLockEnabled = appLockEnabled,
                            onOpenAppLockSetup = if (resolvedAppLockStore != null) {
                                {
                                    backStack.add(NavRoute.PinSecurity)
                                }
                            } else {
                                null
                            },
                            onDisableAppLock = if (resolvedAppLockStore != null) {
                                {
                                    appLockError = null
                                    appLockOverlayMode = AppLockMode.VERIFY_DISABLE.name
                                }
                            } else {
                                null
                            },
                            onSubmitDetailsRequest = { field, value, reason ->
                                profileViewModel?.submitDetailsRequest(field, value, reason)
                            },
                            onCancelDetailsRequest = { id ->
                                profileViewModel?.cancelDetailsRequest(id)
                            },
                            onOpenCheckinRecord = { profileViewModel?.openCheckinRecord() },
                            onDismissCheckinRecord = { profileViewModel?.dismissCheckinRecord() },
                        )
                    }
                    entry<NavRoute.Sessions> {
                        val sessionsViewModel = resolveEntryViewModel(dependencies.sessionsViewModel)
                        LaunchedEffect(sessionsViewModel) {
                            if (sessionsViewModel != null &&
                                sessionsViewModel.uiState.value.isLoading &&
                                sessionsViewModel.uiState.value.sessions.isEmpty()
                            ) {
                                sessionsViewModel.loadSessions()
                            }
                        }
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
                        val notificationsViewModel = resolveEntryViewModel(dependencies.notificationsViewModel)
                        LaunchedEffect(notificationsViewModel) {
                            if (notificationsViewModel != null &&
                                notificationsViewModel.uiState.value.isLoading &&
                                notificationsViewModel.uiState.value.items.isEmpty()
                            ) {
                                notificationsViewModel.loadNotifications()
                            }
                        }
                        val notificationsState = if (notificationsViewModel != null) {
                            val collected by notificationsViewModel.uiState.collectAsStateWithLifecycle()
                            collected
                        } else {
                            NotificationsUiState(isLoading = false)
                        }
                        LaunchedEffect(notificationsState.pendingTarget) {
                            val pending = notificationsState.pendingTarget ?: return@LaunchedEffect
                            if (pending !is PushTarget.Notifications) {
                                val dest = pending.toNavRoute()
                                if (backStack.lastOrNull() != dest) {
                                    backStack.add(dest)
                                }
                            }
                            notificationsViewModel?.consumeTarget()
                        }
                        val allMarkedToast = fiveHrStringResource(R.string.v13_notif_all_marked_read)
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
                            onMarkAllRead = { notificationsViewModel?.markAllRead(toastMessage = allMarkedToast) },
                        )
                    }
                    entry<NavRoute.Attendance> {
                        val attendanceViewModel = resolveEntryViewModel(dependencies.attendanceViewModel)
                        val context = LocalContext.current
                        val locationPermissionLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.RequestMultiplePermissions(),
                        ) { permissions ->
                            val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
                            val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                            attendanceViewModel?.onLocationPermissionResult(
                                fineGranted = fineGranted,
                                coarseGranted = coarseGranted,
                            )
                        }
                        val cameraPermissionLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.RequestPermission(),
                        ) { granted ->
                            attendanceViewModel?.onCameraPermissionResult(granted = granted)
                        }
                        fun hasCameraPermission(): Boolean =
                            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                        fun openAppSettings() {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        }
                        LaunchedEffect(attendanceViewModel) {
                            if (attendanceViewModel != null &&
                                attendanceViewModel.uiState.value.isLoading &&
                                attendanceViewModel.uiState.value.summary == null
                            ) {
                                attendanceViewModel.loadAttendance()
                            }
                        }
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
                            onRefresh = { attendanceViewModel?.loadAttendance(isRefresh = true) },
                            onSelectMonth = { month -> attendanceViewModel?.loadAttendance(month = month) },
                            showTeamTabs = effectiveShellRole != FiveHrRole.EMPLOYEE,
                            onCorrectionOutTimeChanged = { attendanceViewModel?.onCorrectionOutTimeChanged(it) },
                            onOpenRequestAccessDialog = { attendanceViewModel?.openRequestAccessDialog() },
                            onDismissRequestAccessDialog = { attendanceViewModel?.dismissRequestAccessDialog() },
                            onSubmitAccessRequest = { attendanceViewModel?.submitAccessRequest(it) },
                            onStartCheckin = { action -> attendanceViewModel?.requestGpsCheckin(action = action) },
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
                            onRequestQrScan = {
                                attendanceViewModel?.requestOfficeQrScan(
                                    cameraGranted = hasCameraPermission(),
                                )
                            },
                            onQrCodeScanned = { rawToken -> attendanceViewModel?.onQrCodeScanned(rawToken) },
                            onCancelQrScanner = { attendanceViewModel?.cancelQrScanner() },
                            onOpenFaceLiveness = {
                                attendanceViewModel?.openFaceLiveness(
                                    cameraGranted = hasCameraPermission(),
                                )
                            },
                            onFaceLivenessCompleted = { attendanceViewModel?.onFaceLivenessCompleted() },
                            onFaceLivenessFailed = { message -> attendanceViewModel?.onFaceLivenessFailed(message) },
                            onCancelFaceLiveness = { attendanceViewModel?.cancelFaceLiveness() },
                            onLaunchLocationPermission = {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ),
                                )
                            },
                            onDismissLocationRationale = { attendanceViewModel?.dismissLocationRationale() },
                            onDismissLocationError = { attendanceViewModel?.dismissLocationError() },
                            onLaunchCameraPermission = {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            onDismissCameraRationale = { attendanceViewModel?.dismissCameraRationale() },
                            onOpenAppSettings = { openAppSettings() },
                            onSelectSectionMode = { attendanceViewModel?.selectSectionMode(it) },
                            onSelectTeamDayFilter = { attendanceViewModel?.selectTeamDayFilter(it) },
                            onTeamPeopleQueryChanged = { attendanceViewModel?.onTeamPeopleQueryChanged(it) },
                            onOpenPersonMonth = { attendanceViewModel?.openPersonMonth(it) },
                            onDismissPersonMonth = { attendanceViewModel?.dismissPersonMonth() },
                            onRetryTeamOrSetup = {
                                attendanceViewModel?.selectSectionMode(attendanceState.sectionMode)
                            },
                        )
                    }
                    entry<NavRoute.Leave> {
                        val leaveViewModel = resolveEntryViewModel(dependencies.leaveViewModel)
                        LaunchedEffect(leaveViewModel) {
                            if (leaveViewModel != null &&
                                leaveViewModel.uiState.value.isLoading &&
                                leaveViewModel.uiState.value.types.isEmpty() &&
                                leaveViewModel.uiState.value.balances.isEmpty()
                            ) {
                                leaveViewModel.loadLeave()
                            }
                        }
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
                            onRefresh = { leaveViewModel?.loadLeave(isRefresh = true) },
                            onSelectScope = { leaveViewModel?.selectScope(it) },
                            onSelectStatusFilter = { leaveViewModel?.selectStatusFilter(it) },
                            onOpenRequestDialog = { leaveViewModel?.openRequestDialog() },
                            onDismissRequestDialog = { leaveViewModel?.dismissRequestDialog() },
                            onFormTypeChanged = { leaveViewModel?.onFormTypeChanged(it) },
                            onFormFromDateChanged = { leaveViewModel?.onFormFromDateChanged(it) },
                            onFormToDateChanged = { leaveViewModel?.onFormToDateChanged(it) },
                            onFormDateRangeSelected = { f, t -> leaveViewModel?.onFormDateRangeSelected(f, t) },
                            onFormReasonChanged = { leaveViewModel?.onFormReasonChanged(it) },
                            onUploadAttachment = { name, mime, bytes ->
                                leaveViewModel?.uploadLeaveAttachment(name, mime, bytes)
                            },
                            onClearAttachment = { leaveViewModel?.clearLeaveAttachment() },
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
                            onAskQuestion = { id, msg -> leaveViewModel?.askQuestionOnRequest(id, msg) },
                            onReplyQuestion = { id, msg -> leaveViewModel?.replyToQuestion(id, msg) },
                            onUnapproveRequest = { id -> leaveViewModel?.unapproveLeaveRequest(id) },
                        )
                    }
                    entry<NavRoute.Payslips> {
                        val payslipsViewModel = resolveEntryViewModel(dependencies.payslipsViewModel)
                        LaunchedEffect(payslipsViewModel) {
                            if (payslipsViewModel != null &&
                                payslipsViewModel.uiState.value.isLoading &&
                                payslipsViewModel.uiState.value.payslips.isEmpty()
                            ) {
                                payslipsViewModel.loadPayslips()
                            }
                        }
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
                            onToggleHideAmounts = { payslipsViewModel?.toggleHideAmounts() },
                            onOpenAskAboutPay = { payslipsViewModel?.openAskAboutPayDialog() },
                            onDismissAskAboutPay = { payslipsViewModel?.dismissAskAboutPayDialog() },
                            onSubmitAskAboutPay = { cat, msg -> payslipsViewModel?.submitAskAboutPay(cat, msg) },
                        )
                    }
                    entry<NavRoute.PayrollHub> {
                        val payrollHubViewModel = resolveEntryViewModel(dependencies.payrollHubViewModel)
                        LaunchedEffect(payrollHubViewModel) {
                            if (payrollHubViewModel != null &&
                                payrollHubViewModel.uiState.value.isLoading &&
                                payrollHubViewModel.uiState.value.runs.isEmpty() &&
                                payrollHubViewModel.uiState.value.runDetail == null
                            ) {
                                payrollHubViewModel.loadRuns()
                            }
                        }
                        val payrollHubState = if (payrollHubViewModel != null) {
                            val collected by payrollHubViewModel.uiState.collectAsStateWithLifecycle()
                            collected
                        } else {
                            PayrollHubUiState(isLoading = false)
                        }
                        PayrollHubScreen(
                            state = payrollHubState,
                            onBack = {
                                if (backStack.size > 1) {
                                    backStack.removeAt(backStack.lastIndex)
                                } else {
                                    backStack.add(NavRoute.Home)
                                }
                            },
                            onRetry = { payrollHubViewModel?.loadRuns() },
                            onOpenPeriodPicker = { payrollHubViewModel?.openPeriodPicker() },
                            onDismissPeriodPicker = { payrollHubViewModel?.dismissPeriodPicker() },
                            onSelectRun = { payrollHubViewModel?.selectRun(it) },
                            onOpenSettings = { payrollHubViewModel?.openSettings() },
                            onDismissSettings = { payrollHubViewModel?.dismissSettings() },
                            onToggleAutoEmailPayslips = { payrollHubViewModel?.toggleAutoEmailPayslips(it) },
                            onToggleRequireAttendanceSync = { payrollHubViewModel?.toggleRequireAttendanceSync(it) },
                            onUpdatePaydayOfMonth = { payrollHubViewModel?.updatePaydayOfMonth(it) },
                            onRequestCriticalAction = { payrollHubViewModel?.requestCriticalAction(it) },
                            onDismissCriticalAction = { payrollHubViewModel?.dismissCriticalAction() },
                            onConfirmCriticalAction = { savedMsg ->
                                payrollHubViewModel?.confirmCriticalAction(savedMessage = savedMsg)
                            },
                            onSelectEmployee = { payrollHubViewModel?.selectEmployee(it) },
                            onDismissEmployee = { payrollHubViewModel?.dismissEmployee() },
                            onOpenAdjustmentDialog = { payrollHubViewModel?.openAdjustmentDialog() },
                            onDismissAdjustmentDialog = { payrollHubViewModel?.dismissAdjustmentDialog() },
                            onAdjustmentKindChanged = { payrollHubViewModel?.onAdjustmentKindChanged(it) },
                            onAdjustmentLabelChanged = { payrollHubViewModel?.onAdjustmentLabelChanged(it) },
                            onAdjustmentAmountChanged = { payrollHubViewModel?.onAdjustmentAmountChanged(it) },
                            onSubmitAdjustment = { savedMsg ->
                                payrollHubViewModel?.submitAdjustment(savedMessage = savedMsg)
                            },
                            onRemoveSelectedEmployee = { savedMsg ->
                                payrollHubViewModel?.removeSelectedEmployee(savedMessage = savedMsg)
                            },
                            onOpenRequestAccessDialog = { payrollHubViewModel?.openRequestAccessDialog() },
                            onDismissRequestAccessDialog = { payrollHubViewModel?.dismissRequestAccessDialog() },
                            onSubmitAccessRequest = { payrollHubViewModel?.submitAccessRequest(it) },
                            onCalculateRun = { payrollHubViewModel?.calculateCurrentRun() },
                            onOpenSalaryCalculator = { backStack.add(NavRoute.SalaryCalculator) },
                        )
                    }
                    entry<NavRoute.SalaryCalculator> {
                        SalaryCalculatorScreen(
                            onBack = {
                                if (backStack.size > 1) {
                                    backStack.removeAt(backStack.lastIndex)
                                } else {
                                    backStack.add(NavRoute.Home)
                                }
                            },
                        )
                    }
                    entry<NavRoute.People> {
                        val peopleDocumentsViewModel = resolveEntryViewModel(dependencies.peopleDocumentsViewModel)
                        LaunchedEffect(peopleDocumentsViewModel) {
                            if (peopleDocumentsViewModel != null &&
                                peopleDocumentsViewModel.uiState.value.isLoading &&
                                peopleDocumentsViewModel.uiState.value.people.isEmpty()
                            ) {
                                peopleDocumentsViewModel.selectTab(PeopleDocumentsTab.Directory)
                            }
                        }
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
                            onDismissDetail = { peopleDocumentsViewModel?.dismissPersonDetail(peopleState.personPresentationId) },
                            onOpenEditSheet = { peopleDocumentsViewModel?.openEditSheet(peopleState.personPresentationId) },
                            onDismissEditSheet = { peopleDocumentsViewModel?.dismissEditSheet(peopleState.personPresentationId) },
                            onEditFullNameChanged = { peopleDocumentsViewModel?.onEditFullNameChanged(it, peopleState.personPresentationId) },
                            onEditJobTitleChanged = { peopleDocumentsViewModel?.onEditJobTitleChanged(it, peopleState.personPresentationId) },
                            onEditDepartmentChanged = { peopleDocumentsViewModel?.onEditDepartmentChanged(it, peopleState.personPresentationId) },
                            onEditPhoneChanged = { peopleDocumentsViewModel?.onEditPhoneChanged(it, peopleState.personPresentationId) },
                            onSavePersonEdits = { peopleDocumentsViewModel?.savePersonEdits(peopleState.personPresentationId) },
                            onRequestDownload = { id -> peopleDocumentsViewModel?.requestDocumentDownload(id, peopleState.personPresentationId, peopleState.documentsPresentationId) },
                            onOpenDownloadUrl = { url -> peopleDocumentsViewModel?.takePendingDownloadUrl(url)?.let(onOpenPdfUrl) },
                            onDownloadUrlConsumed = {},
                            onOpenRequestAccessDialog = { peopleDocumentsViewModel?.openRequestAccessDialog() },
                            onDismissRequestAccessDialog = { peopleDocumentsViewModel?.dismissRequestAccessDialog() },
                            onSubmitAccessRequest = { peopleDocumentsViewModel?.submitAccessRequest(it) },
                            onToggleViewMode = { peopleDocumentsViewModel?.toggleViewMode() },
                            onOpenAddPerson = { peopleDocumentsViewModel?.openAddPersonSheet() },
                            onDismissAddPerson = { peopleDocumentsViewModel?.dismissAddPersonSheet(peopleState.addPresentationId) },
                            onAddDraftChanged = { peopleDocumentsViewModel?.onAddDraftChanged(peopleState.addPresentationId, it) },
                            onSubmitAddPerson = { peopleDocumentsViewModel?.submitAddPerson(peopleState.addPresentationId) },
                            onInvitePerson = { peopleDocumentsViewModel?.inviteSelectedPerson(peopleState.personPresentationId, peopleState.signInCapabilityEpoch) },
                            onResetPersonSignIn = { peopleDocumentsViewModel?.resetSelectedPersonSignIn(peopleState.personPresentationId, peopleState.signInCapabilityEpoch) },
                            onRemovePersonAccess = { peopleDocumentsViewModel?.removeSelectedPersonAccess(peopleState.personPresentationId, peopleState.signInCapabilityEpoch) },
                            onValidateInviteLink = { url -> peopleDocumentsViewModel?.validatedInviteLink(peopleState.personPresentationId, url, peopleState.signInCapabilityEpoch) },
                            onOpenPersonDocuments = { peopleDocumentsViewModel?.openPersonDocuments(peopleState.personPresentationId) },
                            onDecideDetailsRequest = { id, decision ->
                                peopleDocumentsViewModel?.decideDetailsRequest(id, decision)
                            },
                            onDecideServiceRequest = { id, decision ->
                                peopleDocumentsViewModel?.decideServiceRequest(id, decision)
                            },
                        )
                    }
                    entry<NavRoute.Documents> {
                        val peopleDocumentsViewModel = resolveEntryViewModel(dependencies.peopleDocumentsViewModel)
                        LaunchedEffect(peopleDocumentsViewModel) {
                            if (peopleDocumentsViewModel != null &&
                                (peopleDocumentsViewModel.uiState.value.activeTab != PeopleDocumentsTab.Documents ||
                                    (peopleDocumentsViewModel.uiState.value.isLoading &&
                                        peopleDocumentsViewModel.uiState.value.documents.isEmpty()))
                            ) {
                                peopleDocumentsViewModel.selectTab(PeopleDocumentsTab.Documents)
                            }
                        }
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
                            onDismissDetail = { peopleDocumentsViewModel?.dismissPersonDetail(peopleState.personPresentationId) },
                            onOpenEditSheet = { peopleDocumentsViewModel?.openEditSheet(peopleState.personPresentationId) },
                            onDismissEditSheet = { peopleDocumentsViewModel?.dismissEditSheet(peopleState.personPresentationId) },
                            onEditFullNameChanged = { peopleDocumentsViewModel?.onEditFullNameChanged(it, peopleState.personPresentationId) },
                            onEditJobTitleChanged = { peopleDocumentsViewModel?.onEditJobTitleChanged(it, peopleState.personPresentationId) },
                            onEditDepartmentChanged = { peopleDocumentsViewModel?.onEditDepartmentChanged(it, peopleState.personPresentationId) },
                            onEditPhoneChanged = { peopleDocumentsViewModel?.onEditPhoneChanged(it, peopleState.personPresentationId) },
                            onSavePersonEdits = { peopleDocumentsViewModel?.savePersonEdits(peopleState.personPresentationId) },
                            onRequestDownload = { id -> peopleDocumentsViewModel?.requestDocumentDownload(id, peopleState.personPresentationId, peopleState.documentsPresentationId) },
                            onOpenDownloadUrl = { url -> peopleDocumentsViewModel?.takePendingDownloadUrl(url)?.let(onOpenPdfUrl) },
                            onDownloadUrlConsumed = {},
                            onOpenRequestAccessDialog = { peopleDocumentsViewModel?.openRequestAccessDialog() },
                            onDismissRequestAccessDialog = { peopleDocumentsViewModel?.dismissRequestAccessDialog() },
                            onSubmitAccessRequest = { peopleDocumentsViewModel?.submitAccessRequest(it) },
                            onToggleViewMode = { peopleDocumentsViewModel?.toggleViewMode() },
                            onOpenAddPerson = { peopleDocumentsViewModel?.openAddPersonSheet() },
                            onDismissAddPerson = { peopleDocumentsViewModel?.dismissAddPersonSheet(peopleState.addPresentationId) },
                            onAddDraftChanged = { peopleDocumentsViewModel?.onAddDraftChanged(peopleState.addPresentationId, it) },
                            onSubmitAddPerson = { peopleDocumentsViewModel?.submitAddPerson(peopleState.addPresentationId) },
                            onInvitePerson = { peopleDocumentsViewModel?.inviteSelectedPerson(peopleState.personPresentationId, peopleState.signInCapabilityEpoch) },
                            onResetPersonSignIn = { peopleDocumentsViewModel?.resetSelectedPersonSignIn(peopleState.personPresentationId, peopleState.signInCapabilityEpoch) },
                            onRemovePersonAccess = { peopleDocumentsViewModel?.removeSelectedPersonAccess(peopleState.personPresentationId, peopleState.signInCapabilityEpoch) },
                            onValidateInviteLink = { url -> peopleDocumentsViewModel?.validatedInviteLink(peopleState.personPresentationId, url, peopleState.signInCapabilityEpoch) },
                            onOpenPersonDocuments = { peopleDocumentsViewModel?.openPersonDocuments(peopleState.personPresentationId) },
                            onDecideDetailsRequest = { id, decision ->
                                peopleDocumentsViewModel?.decideDetailsRequest(id, decision)
                            },
                            onDecideServiceRequest = { id, decision ->
                                peopleDocumentsViewModel?.decideServiceRequest(id, decision)
                            },
                        )
                    }
                    entry<NavRoute.Approvals> {
                        val approvalsViewModel = resolveEntryViewModel(dependencies.approvalsViewModel)
                        LaunchedEffect(approvalsViewModel) {
                            if (approvalsViewModel != null &&
                                approvalsViewModel.uiState.value.isLoading &&
                                approvalsViewModel.uiState.value.items.isEmpty()
                            ) {
                                approvalsViewModel.loadQueue()
                            }
                        }
                        val approvalsState = if (approvalsViewModel != null) {
                            val collected by approvalsViewModel.uiState.collectAsStateWithLifecycle()
                            collected
                        } else {
                            ApprovalsUiState(isLoading = false)
                        }
                        val savedToastLabel = fiveHrStringResource(R.string.appr_saved_toast)
                        val batchAllFmt = fiveHrStringResource(R.string.v13_appr_batch_result, 0)
                        val batchPartialFmt = fiveHrStringResource(R.string.v13_appr_batch_partial, 0, 0)
                        ApprovalsScreen(
                            state = approvalsState,
                            onBack = {
                                if (backStack.size > 1) {
                                    backStack.removeAt(backStack.lastIndex)
                                } else {
                                    backStack.add(NavRoute.Home)
                                }
                            },
                            onRetry = { approvalsViewModel?.loadQueue() },
                            onRefresh = { approvalsViewModel?.loadQueue(isRefresh = true) },
                            onSelectBucket = { approvalsViewModel?.selectBucket(it) },
                            onSelectKind = { approvalsViewModel?.selectKind(it) },
                            onItemClick = { approvalsViewModel?.openDetail(it) },
                            onDismissDetail = { approvalsViewModel?.dismissDetail() },
                            onDecisionNoteChanged = { approvalsViewModel?.onDecisionNoteChanged(it) },
                            onSubmitDecision = { decision ->
                                approvalsViewModel?.submitDecision(
                                    decision = decision,
                                    savedMessage = savedToastLabel,
                                )
                            },
                            onMarkReceiptChecked = {
                                approvalsViewModel?.markReceiptChecked(savedMessage = savedToastLabel)
                            },
                            onToggleBatchMode = { approvalsViewModel?.toggleBatchMode() },
                            onToggleBatchItem = { approvalsViewModel?.toggleBatchItem(it) },
                            onApproveSelectedBatch = {
                                approvalsViewModel?.approveSelectedBatch { ok, skipped ->
                                    if (skipped == 0) {
                                        batchAllFmt.replace("0", ok.toString())
                                    } else {
                                        batchPartialFmt.replaceFirst("0", ok.toString()).replaceFirst("0", skipped.toString())
                                    }
                                }
                            },
                            onOpenRelatedSection = { sectionKind ->
                                when (sectionKind) {
                                    "leave" -> backStack.add(NavRoute.Leave)
                                    "attendance" -> backStack.add(NavRoute.Attendance)
                                    "payroll" -> backStack.add(NavRoute.PayrollHub)
                                }
                            },
                            onOpenRequestAccessDialog = { approvalsViewModel?.openRequestAccessDialog() },
                            onDismissRequestAccessDialog = { approvalsViewModel?.dismissRequestAccessDialog() },
                            onSubmitAccessRequest = { approvalsViewModel?.submitAccessRequest(it) },
                        )
                    }
                    entry<NavRoute.Dina> {
                        val dinaViewModel = resolveEntryViewModel(dependencies.dinaViewModel)
                        LaunchedEffect(dinaViewModel, pendingDinaPrompt) {
                            val prompt = pendingDinaPrompt
                            if (dinaViewModel != null && !prompt.isNullOrBlank()) {
                                dinaViewModel.onInputChanged(prompt)
                                pendingDinaPrompt = null
                            }
                        }
                        val dinaState = if (dinaViewModel != null) {
                            val collected by dinaViewModel.uiState.collectAsStateWithLifecycle()
                            collected
                        } else {
                            DinaUiState()
                        }
                        val savedToastLabel = fiveHrStringResource(R.string.dina_chat_saved_toast)
                        val resetToastLabel = fiveHrStringResource(R.string.dina_chat_reset_toast)
                        DinaScreen(
                            state = dinaState,
                            onBack = {
                                if (backStack.size > 1) {
                                    backStack.removeAt(backStack.lastIndex)
                                } else {
                                    backStack.add(NavRoute.Home)
                                }
                            },
                            onInputChanged = { dinaViewModel?.onInputChanged(it) },
                            onSendMessage = { overrideText -> dinaViewModel?.sendMessage(overrideText) },
                            onStopStreaming = { dinaViewModel?.stopStreaming() },
                            onConfirmProposal = { proposal ->
                                dinaViewModel?.confirmProposal(
                                    proposal = proposal,
                                    savedMessage = savedToastLabel,
                                )
                            },
                            onDeclineProposal = { proposal ->
                                dinaViewModel?.declineProposal(
                                    proposal = proposal,
                                    savedMessage = savedToastLabel,
                                )
                            },
                            onOpenHistory = { dinaViewModel?.openHistory() },
                            onDismissHistory = { dinaViewModel?.dismissHistory() },
                            onSelectThread = { dinaViewModel?.selectThread(it) },
                            onNewChat = { dinaViewModel?.startNewChat() },
                            onOpenSettings = { dinaViewModel?.openSettings() },
                            onDismissSettings = { dinaViewModel?.dismissSettings() },
                            onUpdateLanguage = { dinaViewModel?.updatePreferenceLanguage(it) },
                            onToggleTypingSound = { dinaViewModel?.toggleTypingSound(it) },
                            onToggleSendVibration = { dinaViewModel?.toggleSendVibration(it) },
                            onToggleMemoryEnabled = { dinaViewModel?.toggleMemoryEnabled(it) },
                            onDeleteMemory = { dinaViewModel?.deleteMemory(it) },
                            onRequestResetPreferences = { dinaViewModel?.requestResetPreferences() },
                            onDismissResetPreferences = { dinaViewModel?.dismissResetPreferences() },
                            onConfirmResetPreferences = {
                                dinaViewModel?.confirmResetPreferences(savedMessage = resetToastLabel)
                            },
                            onOpenRequestAccessDialog = { dinaViewModel?.openRequestAccessDialog() },
                            onDismissRequestAccessDialog = { dinaViewModel?.dismissRequestAccessDialog() },
                            onSubmitAccessRequest = { dinaViewModel?.submitAccessRequest(it) },
                            onOpenTools = { dinaViewModel?.openToolsSheet() },
                            onDismissTools = { dinaViewModel?.dismissToolsSheet() },
                            onRunAutomationAction = { id, action ->
                                dinaViewModel?.runAutomationAction(id, action)
                            },
                            onDownloadArtifact = { id -> dinaViewModel?.openArtifactDownload(id) },
                            onOpenArtifactUrl = onOpenPdfUrl,
                            onArtifactUrlConsumed = { dinaViewModel?.consumePendingArtifactUrl() },
                            onApplyQuickPrefix = { prefix -> dinaViewModel?.applyQuickPrefix(prefix) },
                        )
                    }
                    entry<NavRoute.Hiring> {
                        val hiringViewModel = resolveEntryViewModel(dependencies.hiringViewModel)
                        LaunchedEffect(hiringViewModel, sharedCvAttachment) {
                            if (hiringViewModel != null && sharedCvAttachment != null) {
                                hiringViewModel.setPendingSharedCv(sharedCvAttachment)
                                onSharedCvConsumed()
                            }
                        }
                        LaunchedEffect(hiringViewModel, pendingHiringTab) {
                            val targetTab = pendingHiringTab
                            if (hiringViewModel != null && targetTab != null) {
                                hiringViewModel.selectTab(targetTab)
                                pendingHiringTab = null
                            }
                        }
                        LaunchedEffect(hiringViewModel) {
                            if (hiringViewModel != null &&
                                hiringViewModel.uiState.value.isLoading &&
                                hiringViewModel.uiState.value.stages.isEmpty() &&
                                hiringViewModel.uiState.value.candidates.isEmpty() &&
                                !hiringViewModel.uiState.value.isDenied
                            ) {
                                hiringViewModel.loadBoard()
                            }
                        }
                        val hiringState = if (hiringViewModel != null) {
                            val collected by hiringViewModel.uiState.collectAsStateWithLifecycle()
                            collected
                        } else {
                            HiringUiState(isLoading = false)
                        }
                        HiringScreen(
                            state = hiringState,
                            onBack = {
                                if (backStack.size > 1) {
                                    backStack.removeAt(backStack.lastIndex)
                                } else {
                                    backStack.add(NavRoute.Home)
                                }
                            },
                            onRetry = { hiringViewModel?.retryCurrentTab() },
                            onSelectTab = { hiringViewModel?.selectTab(it) },
                            onSearchQueryChanged = { hiringViewModel?.onSearchQueryChanged(it) },
                            onSelectStage = { hiringViewModel?.selectStage(it) },
                            onCandidateClick = { hiringViewModel?.openCandidateDetail(it) },
                            onDismissCandidate = { hiringViewModel?.dismissCandidateDetail() },
                            onOpenMoveStageSheet = { hiringViewModel?.openMoveStageSheet() },
                            onDismissMoveStageSheet = { hiringViewModel?.dismissMoveStageSheet() },
                            onMoveNoteChanged = { hiringViewModel?.onMoveNoteChanged(it) },
                            onMoveCandidateToStage = { candidate, targetStageKey, savedMsg ->
                                hiringViewModel?.moveCandidateToStage(
                                    candidate = candidate,
                                    targetStageKey = targetStageKey,
                                    savedMessage = savedMsg,
                                )
                            },
                            onRequestArchiveCandidate = { hiringViewModel?.requestArchiveCandidate(it) },
                            onDismissArchiveCandidate = { hiringViewModel?.dismissArchiveCandidate() },
                            onArchiveReasonChanged = { hiringViewModel?.onArchiveReasonChanged(it) },
                            onConfirmArchiveCandidate = { savedMsg ->
                                hiringViewModel?.confirmArchiveCandidate(savedMessage = savedMsg)
                            },
                            onRestoreCandidate = { candidate, savedMsg ->
                                hiringViewModel?.restoreCandidate(
                                    candidate = candidate,
                                    savedMessage = savedMsg,
                                )
                            },
                            onOpenExternalUrl = onOpenUpdateUrl,
                            onOpenRequestAccessDialog = { hiringViewModel?.openRequestAccessDialog() },
                            onDismissRequestAccessDialog = { hiringViewModel?.dismissRequestAccessDialog() },
                            onSubmitAccessRequest = { hiringViewModel?.submitAccessRequest(it) },
                            onOpenAddCandidate = { hiringViewModel?.openAddCandidateDialog() },
                            onDismissAddCandidate = { hiringViewModel?.dismissAddCandidateDialog() },
                            onSubmitAddCandidate = { name, headline, source ->
                                hiringViewModel?.submitAddCandidate(name, headline, source)
                            },
                            onAddCandidateNote = { body ->
                                hiringViewModel?.addNoteForSelectedCandidate(body)
                            },
                            onOpenCandidateCv = { hiringViewModel?.openSelectedCandidateCv() },
                            onCvUrlConsumed = { hiringViewModel?.consumePendingCvUrl() },
                            onPickCvFromDevice = { attachment -> hiringViewModel?.setPendingSharedCv(attachment) },
                            onDismissSharedCv = { hiringViewModel?.dismissPendingSharedCv() },
                            onAttachSharedCvToSelectedCandidate = { attachedMsg ->
                                hiringViewModel?.attachPendingCvToSelectedCandidate(
                                    readBytes = onReadSharedCvBytes,
                                    attachedMessage = attachedMsg,
                                )
                            },
                        )
                    }
                    entry<NavRoute.Company> {
                        val companyViewModel = resolveEntryViewModel(dependencies.companyViewModel)
                        LaunchedEffect(companyViewModel, pendingCompanyTab, pendingCompanyOpsCategory, pendingCompanySearchQuery) {
                            if (companyViewModel != null) {
                                val targetTab = pendingCompanyTab
                                if (targetTab != null) {
                                    companyViewModel.selectTab(targetTab)
                                    pendingCompanyTab = null
                                }
                                val targetCat = pendingCompanyOpsCategory
                                if (targetCat != null) {
                                    companyViewModel.selectOperationsCategory(targetCat)
                                    pendingCompanyOpsCategory = null
                                }
                                val targetQuery = pendingCompanySearchQuery
                                if (!targetQuery.isNullOrBlank()) {
                                    companyViewModel.onSearchQueryChanged(targetQuery)
                                    companyViewModel.submitSearch()
                                    pendingCompanySearchQuery = null
                                }
                            }
                        }
                        LaunchedEffect(companyViewModel) {
                            if (companyViewModel != null &&
                                companyViewModel.uiState.value.isLoading &&
                                companyViewModel.uiState.value.settings == null &&
                                !companyViewModel.uiState.value.isDenied
                            ) {
                                companyViewModel.loadHub()
                            }
                        }
                        val companyState = if (companyViewModel != null) {
                            val collected by companyViewModel.uiState.collectAsStateWithLifecycle()
                            collected
                        } else {
                            CompanyUiState(isLoading = false)
                        }
                        CompanyScreen(
                            state = companyState,
                            onBack = {
                                if (backStack.size > 1) {
                                    backStack.removeAt(backStack.lastIndex)
                                } else {
                                    backStack.add(NavRoute.Home)
                                }
                            },
                            onRetry = { companyViewModel?.loadHub() },
                            onSelectTab = { companyViewModel?.selectTab(it) },
                            onSearchQueryChanged = { companyViewModel?.onSearchQueryChanged(it) },
                            onSubmitSearch = { companyViewModel?.submitSearch() },
                            onClearSearch = { companyViewModel?.clearSearch() },
                            onTogglePushApprovals = { companyViewModel?.togglePushApprovals(it) },
                            onTogglePushPayroll = { companyViewModel?.togglePushPayroll(it) },
                            onTogglePushAnnouncements = { companyViewModel?.togglePushAnnouncements(it) },
                            onSelectOperationsCategory = { companyViewModel?.selectOperationsCategory(it) },
                            onToggleTaskStatus = { task, savedMsg ->
                                companyViewModel?.toggleTaskStatus(task = task, savedMessage = savedMsg)
                            },
                            onSupportSubjectChanged = { companyViewModel?.onSupportSubjectChanged(it) },
                            onSupportMessageChanged = { companyViewModel?.onSupportMessageChanged(it) },
                            onSubmitSupportTicket = { savedMsg ->
                                companyViewModel?.submitSupportTicket(savedMessage = savedMsg)
                            },
                            onOpenBilling = { backStack.add(NavRoute.Billing) },
                            onOpenSessions = { backStack.add(NavRoute.Sessions) },
                            onToggleLanguage = onToggleLanguage,
                            onOpenRequestAccessDialog = { companyViewModel?.openRequestAccessDialog() },
                            onDismissRequestAccessDialog = { companyViewModel?.dismissRequestAccessDialog() },
                            onSubmitAccessRequest = { companyViewModel?.submitAccessRequest(it) },
                            onOpenDina = { backStack.add(NavRoute.Dina) },
                            onClickSearchResult = { hit ->
                                when (hit.kind.trim().lowercase()) {
                                    "person", "employee", "people" -> backStack.add(NavRoute.People)
                                    "document", "doc" -> backStack.add(NavRoute.Documents)
                                    "candidate", "role", "interview", "hiring" -> backStack.add(NavRoute.Hiring)
                                    "leave" -> backStack.add(NavRoute.Leave)
                                    "attendance" -> backStack.add(NavRoute.Attendance)
                                    "payroll", "payslip" -> backStack.add(NavRoute.PayrollHub)
                                    "approval", "request" -> backStack.add(NavRoute.Approvals)
                                    "billing", "invoice" -> backStack.add(NavRoute.Billing)
                                    else -> backStack.add(NavRoute.People)
                                }
                            },
                        )
                    }
                    entry<NavRoute.Billing> {
                        val billingViewModel = resolveEntryViewModel(dependencies.billingViewModel)
                        LaunchedEffect(billingViewModel) {
                            if (billingViewModel != null &&
                                billingViewModel.uiState.value.isLoading &&
                                billingViewModel.uiState.value.overview == null &&
                                !billingViewModel.uiState.value.isDenied
                            ) {
                                billingViewModel.loadBilling()
                            }
                        }
                        val billingState = if (billingViewModel != null) {
                            val collected by billingViewModel.uiState.collectAsStateWithLifecycle()
                            collected
                        } else {
                            BillingUiState(isLoading = false)
                        }
                        BillingScreen(
                            state = billingState,
                            onBack = {
                                if (backStack.size > 1) {
                                    backStack.removeAt(backStack.lastIndex)
                                } else {
                                    backStack.add(NavRoute.Home)
                                }
                            },
                            onRetry = { billingViewModel?.loadBilling() },
                            onRequestInvoicePdf = { billingViewModel?.requestInvoicePdf(it) },
                            onOpenPdfUrl = onOpenPdfUrl,
                            onOpenPdfBytes = onOpenPdfBytes,
                            onPdfUrlConsumed = { billingViewModel?.consumePendingPdfUrl() },
                            onOpenRequestAccessDialog = { billingViewModel?.openRequestAccessDialog() },
                            onDismissRequestAccessDialog = { billingViewModel?.dismissRequestAccessDialog() },
                            onSubmitAccessRequest = { billingViewModel?.submitAccessRequest(it) },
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
                            onSelectFactor = { authViewModel?.onMfaFactorSelected(it) },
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
                                } else if (authViewModel != null) {
                                    authViewModel.signOut()
                                } else {
                                    backStack.clear()
                                    backStack.add(NavRoute.SignIn)
                                }
                            },
                            onToggleLanguage = onToggleLanguage,
                        )
                    }
                },
            )
        }
            }
        }
        val wrongPinLabel = fiveHrStringResource(R.string.v13_lock_wrong_pin)
        val activeOverlayMode = appLockOverlayMode?.let { runCatching { AppLockMode.valueOf(it) }.getOrNull() }
        val shouldShowLockGate = canHandlePush &&
            resolvedAppLockStore != null &&
            appLockEnabled &&
            !appLockUnlocked &&
            activeOverlayMode == null

        if (activeOverlayMode != null && resolvedAppLockStore != null) {
            AppLockScreen(
                mode = activeOverlayMode,
                errorMessage = appLockError,
                onVerifyCurrentPin = { pin -> resolvedAppLockStore.verifyPin(pin) },
                onSubmitPin = { pin ->
                    appLockScope.launch {
                        when (activeOverlayMode) {
                            AppLockMode.SETUP, AppLockMode.CHANGE_PIN -> {
                                resolvedAppLockStore.setPin(pin)
                                appLockUnlocked = true
                                appLockOverlayMode = null
                                appLockError = null
                            }
                            AppLockMode.VERIFY_DISABLE -> {
                                if (resolvedAppLockStore.verifyPin(pin)) {
                                    resolvedAppLockStore.disableLock()
                                    appLockUnlocked = false
                                    appLockOverlayMode = null
                                    appLockError = null
                                } else {
                                    appLockError = wrongPinLabel
                                }
                            }
                            AppLockMode.UNLOCK -> {
                                if (resolvedAppLockStore.verifyPin(pin)) {
                                    appLockUnlocked = true
                                    appLockOverlayMode = null
                                    appLockError = null
                                } else {
                                    appLockError = wrongPinLabel
                                }
                            }
                        }
                    }
                },
                onCancelSetup = {
                    appLockOverlayMode = null
                    appLockError = null
                },
            )
        } else if (shouldShowLockGate) {
            AppLockScreen(
                mode = AppLockMode.UNLOCK,
                errorMessage = appLockError,
                biometricEnabled = biometricEnabled,
                onBiometricSuccess = {
                    appLockUnlocked = true
                    appLockError = null
                },
                onSubmitPin = { pin ->
                    appLockScope.launch {
                        if (resolvedAppLockStore.verifyPin(pin)) {
                            appLockUnlocked = true
                            appLockError = null
                        } else {
                            appLockError = wrongPinLabel
                        }
                    }
                },
                onSignOut = if (authViewModel != null) {
                    {
                        appLockScope.launch { resolvedAppLockStore.disableLock() }
                        authViewModel.signOut()
                    }
                } else {
                    null
                },
            )
        }
        if (showPersistentSearchSheet) {
            val isEmployee = effectiveShellRole == FiveHrRole.EMPLOYEE
            val shortcuts = buildList {
                add(QuickSearchShortcut("attendance", fiveHrStringResource(R.string.home_tab_attendance), "clock") { backStack.add(NavRoute.Attendance) })
                add(QuickSearchShortcut("leave", fiveHrStringResource(R.string.v13_tab_leave), "palmtree") { backStack.add(NavRoute.Leave) })
                if (!isEmployee) {
                    add(QuickSearchShortcut("people", fiveHrStringResource(R.string.v13_tab_people), "people") { backStack.add(NavRoute.People) })
                    add(QuickSearchShortcut("approvals", fiveHrStringResource(R.string.home_tab_requests), "check") { backStack.add(NavRoute.Approvals) })
                }
                if (!isEmployee && effectiveShellRole != FiveHrRole.MANAGER) {
                    add(QuickSearchShortcut("hiring", fiveHrStringResource(R.string.v13_tab_hiring), "briefcase") { backStack.add(NavRoute.Hiring) })
                    add(QuickSearchShortcut("payroll", fiveHrStringResource(R.string.v13_tab_payroll), "payroll") { backStack.add(NavRoute.PayrollHub) })
                    add(QuickSearchShortcut("billing", fiveHrStringResource(R.string.bil_more_row), "document") { backStack.add(NavRoute.Billing) })
                }
                add(QuickSearchShortcut("payslips", fiveHrStringResource(R.string.v13_tab_pay), "payroll") { backStack.add(NavRoute.Payslips) })
                add(QuickSearchShortcut("dina", fiveHrStringResource(R.string.dina_more_row), "bell_ring") { backStack.add(NavRoute.Dina) })
                add(QuickSearchShortcut("profile", fiveHrStringResource(R.string.home_more_profile), "user") { backStack.add(NavRoute.ProfileHub) })
            }
            FiveGlobalSearchSheet(
                shortcuts = shortcuts,
                onOpenWorkspaceSearch = { backStack.add(NavRoute.Company) },
                onOpenWorkspaceSearchWithQuery = { q ->
                    pendingCompanySearchQuery = q
                    backStack.add(NavRoute.Company)
                },
                onAskDinaWithQuery = { q ->
                    pendingDinaPrompt = q
                    backStack.add(NavRoute.Dina)
                },
                onDismiss = { showPersistentSearchSheet = false },
            )
        }
        if (undoController != null) {
            UndoToastHost(
                controller = undoController,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private inline fun <reified VM : ViewModel> resolveEntryViewModel(
    noinline overrideFactory: (() -> VM)?,
): VM? {
    if (overrideFactory != null) {
        return viewModel { overrideFactory() }
    }
    return if (GlobalContext.getOrNull() != null) {
        koinViewModel<VM>()
    } else {
        null
    }
}

private fun isAuthOrLaunchRoute(route: NavKey): Boolean = when (route) {
    NavRoute.Launch,
    NavRoute.SignIn,
    NavRoute.SignUp,
    NavRoute.MfaChallenge,
    NavRoute.TermsAccept,
    NavRoute.AccountDeletion,
    -> true
    else -> false
}

private fun PushTarget.toNavRoute(): NavRoute = when (this) {
    PushTarget.Home -> NavRoute.Home
    PushTarget.Notifications -> NavRoute.Notifications
    PushTarget.Attendance -> NavRoute.Attendance
    PushTarget.Leave -> NavRoute.Leave
    PushTarget.Payslips -> NavRoute.Payslips
    PushTarget.PayrollHub -> NavRoute.PayrollHub
    PushTarget.People -> NavRoute.People
    PushTarget.Documents -> NavRoute.Documents
    PushTarget.Approvals -> NavRoute.Approvals
    PushTarget.Dina -> NavRoute.Dina
    PushTarget.Hiring -> NavRoute.Hiring
    PushTarget.Company -> NavRoute.Company
    PushTarget.Billing -> NavRoute.Billing
    PushTarget.AccountDeletion -> NavRoute.AccountDeletion
}

private fun legacyAreaToPushTarget(area: String): PushTarget = when (area.trim().lowercase()) {
    "leave", "leaves" -> PushTarget.Leave
    "payslip", "payslips", "payroll" -> PushTarget.Payslips
    "attendance" -> PushTarget.Attendance
    "people", "directory" -> PushTarget.People
    "documents", "document" -> PushTarget.Documents
    "notifications", "notification" -> PushTarget.Notifications
    "approval", "approvals", "access_request", "request", "requests" -> PushTarget.Approvals
    "dina", "assistant" -> PushTarget.Dina
    "hiring", "candidate", "candidates", "interview", "interviews" -> PushTarget.Hiring
    "company", "settings", "tasks", "calendar", "projects", "assets", "audit", "support", "reports" -> PushTarget.Company
    "billing", "plan", "invoice", "invoices" -> PushTarget.Billing
    else -> PushTarget.Notifications
}
