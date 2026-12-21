package space.thefive.hr.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.thefive.hr.BuildConfig
import space.thefive.hr.R
import space.thefive.hr.mobile.lane6OpenWeb
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme
import space.thefive.hr.telemetry.Telemetry
import space.thefive.hr.telemetry.LocalScreenFailure
import space.thefive.hr.telemetry.ScreenLoad
import space.thefive.hr.telemetry.TelemetryScreenGuard
import space.thefive.hr.telemetry.TelemetryLevel
import space.thefive.hr.telemetry.TelemetryNames

@Composable
/**
 * The app's root. [initialArea] is where a tapped notification asked to land, and [onAreaConsumed]
 * clears it so the same tap does not move the person again after a recomposition.
 */
internal fun MobileEntry(arabic: Boolean, onLanguage: () -> Unit, initialArea: String? = null,
                         onAreaConsumed: () -> Unit = {}) {
    val context = LocalContext.current.applicationContext
    val apiBase = BuildConfig.FIVEHR_API_BASE_URL
    // A build names only its API, and the API answers where to sign in: no project URL and
    // no key is compiled into the app.
    var config by remember { mutableStateOf<MobileConfig?>(null) }
    var readingConfig by remember { mutableStateOf(apiBase.isNotBlank()) }
    LaunchedEffect(apiBase) {
        if (apiBase.isNotBlank()) {
            config = runCatching { withContext(Dispatchers.IO) { fetchMobileConfig(apiBase) } }.getOrNull()
        }
        readingConfig = false
    }
    val scope = rememberCoroutineScope()
    val session = remember(context, config) {
        config?.let { MobileSession(StagingAuth(it), KeystoreRefreshStore(context), StagingMeTransport(it)) }
    }
    var home by remember { mutableStateOf<VerifiedHome?>(null) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var emailTouched by remember { mutableStateOf(false) }
    var passwordTouched by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(session != null) }
    var message by remember { mutableIntStateOf(0) }
    var showProfile by remember { mutableStateOf(false) }
    var showDocuments by remember { mutableStateOf(false) }
    var showAttendance by remember { mutableStateOf(false) }
    var checkinKind by remember { mutableStateOf<PunchKind?>(null) }
    var showPayroll by remember { mutableStateOf(false) }
    var showPeople by remember { mutableStateOf(false) }
    var showLeave by remember { mutableStateOf(false) }
    // A screen that caught its own failure raises it here so the host can draw the card.
    var screenFailure by remember { mutableStateOf<String?>(null) }
    // Raised whenever the dashboard should read itself again, which is every return to Home.
    var homeReload by remember { mutableIntStateOf(0) }
    // The requests lane keeps its own stack; a route here opens it, and back returns to Home.
    var requests by remember { mutableStateOf<RequestsRoute?>(null) }
    // A person's record and the document itself are their own screens now, not a read-only detail.
    var personId by remember { mutableStateOf<String?>(null) }
    var showOfficeSearch by remember { mutableStateOf(false) }
    var showOfficeSetup by remember { mutableStateOf(false) }
    var attendanceDate by remember { mutableStateOf<String?>(null) }
    var showAttendanceVerify by remember { mutableStateOf(false) }
    var showAttendanceRequests by remember { mutableStateOf(false) }
    var showCheckinHelp by remember { mutableStateOf(false) }
    var showAccountSettings by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var mfaNeeded by remember { mutableStateOf(false) }
    var mfaCode by remember { mutableStateOf("") }
    var showNotifications by remember { mutableStateOf(false) }
    var showDina by remember { mutableStateOf(false) }
    var showTeams by remember { mutableStateOf(false) }
    var showWorkplace by remember { mutableStateOf(false) }
    var showHiring by remember { mutableStateOf(false) }
    var showPayrollHr by remember { mutableStateOf(false) }
    var showDinaHub by remember { mutableStateOf(false) }
    var showDinaAutomations by remember { mutableStateOf(false) }
    var showDinaKnowledge by remember { mutableStateOf(false) }
    var showDinaFiles by remember { mutableStateOf(false) }
    var showDinaDaybook by remember { mutableStateOf(false) }
    var openAutomation by remember { mutableStateOf<Lane6Automation?>(null) }
    var showAdminHub by remember { mutableStateOf(false) }
    var adminArea by remember { mutableStateOf<Lane6AdminAreaKey?>(null) }
    var unreadNotifications by remember { mutableIntStateOf(0) }

    suspend fun load(active: MobileSession) {
        val response = active.me()
        if (response.status == 200) {
            val verified = Telemetry.parse("/api/mobile/v1/me") { VerifiedHome.parse(response.body) }
            active.selectWorkspace(verified.workplace)
            home = verified
            message = 0
            // A signed-in moment is the first chance to send anything buffered before it.
            Telemetry.flush()
            unreadNotifications = runCatching {
                val response = active.notifications()
                if(response.status == 200) NotificationList.parse(response.body, verified.workplace).unread else 0
            }.getOrDefault(0)
        } else if (response.status == 403 && response.body.contains("mfa_required")) {
            // The password was right, the second factor is still missing.
            home = null
            mfaNeeded = true
            message = 0
        } else {
            // Only a real authentication rejection ends the session. A 5xx, a 429 or a route that
            // is not there yet says nothing about the token, and signing out for it costs the
            // person their password on the next launch.
            if (response.status == 401) active.signOut()
            home = null
            // A refusal here is the session or the workspace, not a rendering problem: it is
            // counted with its status so a wave of them is visible without reading any screen.
            Telemetry.record(TelemetryNames.SESSION_REJECTED, TelemetryLevel.WARN, "entry",
                mapOf("status" to response.status, "stage" to "session", "route" to "/api/mobile/v1/me"))
            message = when(response.status) {
                403 -> R.string.mobile_access_denied
                429 -> R.string.mobile_rate_limited
                401 -> R.string.mobile_signin_error
                else -> R.string.mobile_unavailable
            }
        }
    }

    LaunchedEffect(session) {
        if (session != null) {
            try {
                if (withContext(Dispatchers.IO) { session.restore() }) load(session)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                // Offline, or one timeout on the way in. The saved refresh token stays: losing the
                // password to a bad signal is worse than showing the sign-in screen again.
                message = R.string.mobile_unavailable
            } finally { busy = false }
        }
    }

    // Push: register this handset once the session can serve a request, and drop the registration when
    // the person signs out below. A failure here is silent: notifications are a convenience, never a
    // reason a screen stops working.
    LaunchedEffect(home) {
        val active = session ?: return@LaunchedEffect
        if (home != null) runCatching { MobilePush.sync(context, active) }
    }
    // A tapped notification opens the part of the app it is about. Areas the phone cannot reach yet
    // (a single payroll run, one document) land on their section instead; deep links are a later lane.
    LaunchedEffect(home, initialArea) {
        val verified = home ?: return@LaunchedEffect
        val area = initialArea ?: return@LaunchedEffect
        if (verified.homeAllowed) {
            when (area) {
                "approvals" -> requests = RequestsRoute.Approvals
                "payroll" -> showPayroll = true
                "documents" -> showDocuments = true
                "attendance" -> showAttendance = true
            }
        }
        onAreaConsumed()
    }

    fun refreshHome() {
        // Home reads itself again after every return, so its counts are never stale.
        homeReload += 1
        // Clear old capabilities before rechecking; do not expose stale grants.
        showProfile = false; showDocuments = false; showAttendance = false; showPeople = false
        showLeave = false
        showAccountSettings = false
        showNotifications = false
        showDina = false; showTeams = false; showWorkplace = false; showHiring = false; showPayrollHr = false
        val previous = home
        home = null
        busy = true
        scope.launch {
            try { load(checkNotNull(session)) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                // Put the person back where they were and say the refresh failed. A transient
                // failure is not a reason to throw away a working session.
                home = previous
                message = R.string.mobile_unavailable
            } finally { busy = false }
        }
    }

    // A build the API no longer accepts stops here, before it can show a screen of failures.
    if (UpdateGate.required || (config?.minSupportedVersion ?: 0) > BuildConfig.VERSION_CODE) {
        MobileUpdateRequired(AppVersion.updateUrl(config?.updateUrl))
        return
    }

    // Asked once, after the person has signed in and seen the app, with the reason in plain words.
    MobilePushPrompt(visible = home != null && !busy && !MobilePush.askedBefore(context), onDone = {})
    if (home != null && !busy) {
        val verified = checkNotNull(home)
        // One failing screen falls back to its own card instead of closing the app. The name
        // follows the same order as the dispatch below, so a report says which screen broke.
        val screenId = when {
            showPayrollHr -> "payroll_hr"
            showHiring -> "hiring"
            showAttendanceVerify -> "attendance_day"
            showAttendanceRequests -> "attendance_requests"
            showCheckinHelp -> "checkin_help"
            attendanceDate != null -> "attendance_day"
            showOfficeSearch -> "workplace_search"
            showOfficeSetup -> "workplace_setup"
            showWorkplace -> "workplace"
            showTeams -> "teams"
            showDinaHub -> "dina_hub"
            showDinaAutomations -> "dina_automations"
            openAutomation != null -> "dina_automations"
            showDinaKnowledge -> "dina_knowledge"
            showDinaFiles -> "dina_files"
            showDinaDaybook -> "dina_daybook"
            showAdminHub -> "admin"
            adminArea != null -> "admin_area"
            showDina -> "dina"
            showNotifications -> "notifications"
            personId != null -> "person"
            requests != null -> "requests"
            showAccountSettings -> "account"
            showProfile -> "profile"
            showDocuments -> "documents"
            showPayroll -> "payroll"
            checkinKind != null -> "checkin"
            showAttendance -> "attendance"
            showPeople -> "people"
            showLeave -> "leave"
            else -> "home"
        }
        val leaveToHome: () -> Unit = {
            showPayrollHr = false; showHiring = false; showAttendanceVerify = false
            showAttendanceRequests = false; showCheckinHelp = false; attendanceDate = null
            showOfficeSearch = false; showOfficeSetup = false; showWorkplace = false
            showTeams = false; showDinaHub = false; showDinaAutomations = false
            openAutomation = null; showDinaKnowledge = false; showDinaFiles = false
            showDinaDaybook = false; showAdminHub = false; adminArea = null; showDina = false
            showNotifications = false; personId = null; requests = null
            showAccountSettings = false; showProfile = false; showDocuments = false
            showPayroll = false; checkinKind = null; showAttendance = false
            showPeople = false; showLeave = false
        }
        TelemetryScreenGuard(
            screen = screenId,
            state = screenFailure?.let { ScreenLoad.Failed(it) } ?: ScreenLoad.Content(Unit),
            onRetry = { screenFailure = null },
            onLeave = leaveToHome,
        ) {
            CompositionLocalProvider(LocalScreenFailure provides { message -> screenFailure = message }) {
        if (showPayrollHr && session != null) {
            MobilePayrollHub(SessionPayrollGateway(session), verified.workplace,
                onBack = { showPayrollHr = false },
                onSessionRejected = { showPayrollHr = false; home = null; message = R.string.mobile_signin_error })
        } else if (showHiring && session != null) {
            MobileHiring(session, verified.workplace, verified.userId,
                onBack = { showHiring = false },
                onSessionRejected = { showHiring = false; home = null; message = R.string.mobile_signin_error })
        } else if (showAttendanceVerify && session != null) {
            AttendanceVerifyScreen(SessionAttendanceApi(session), verified.workplace,
                onBack = { showAttendanceVerify = false },
                onSessionRejected = { showAttendanceVerify = false; home = null; message = R.string.mobile_signin_error },
                onOpenDay = { date, person -> showAttendanceVerify = false; attendanceDate = date })
        } else if (showAttendanceRequests && session != null) {
            AttendanceRequestsScreen(SessionAttendanceApi(session), verified.workplace, openOn = null,
                onBack = { showAttendanceRequests = false },
                onSessionRejected = { showAttendanceRequests = false; home = null; message = R.string.mobile_signin_error })
        } else if (showCheckinHelp && session != null) {
            MobileCheckinHelpScreen(SessionAttendanceApi(session), verified.workplace,
                onBack = { showCheckinHelp = false },
                onSessionRejected = { showCheckinHelp = false; home = null; message = R.string.mobile_signin_error },
                onOpenRequests = { showCheckinHelp = false; showAttendanceRequests = true },
                onAskCorrection = { showCheckinHelp = false; requests = RequestsRoute.Attendance() })
        } else if (attendanceDate != null && session != null) {
            AttendanceDayScreen(SessionAttendanceApi(session), verified.workplace,
                checkNotNull(attendanceDate), employeeId = null,
                canManage = verified.role in setOf("owner", "admin", "hr"),
                onBack = { attendanceDate = null },
                onSessionRejected = { attendanceDate = null; home = null; message = R.string.mobile_signin_error },
                onAskCorrection = { attendanceDate = null; requests = RequestsRoute.Attendance() })
        } else if (showOfficeSearch && session != null) {
            MobileWorkplaceSearchScreen(SessionWorkplaceApi(session), verified.workplace,
                onBack = { showOfficeSearch = false },
                onSessionRejected = { showOfficeSearch = false; home = null; message = R.string.mobile_signin_error })
        } else if (showOfficeSetup && session != null) {
            MobileWorkplaceSetupScreen(SessionWorkplaceApi(session), verified.workplace,
                onBack = { showOfficeSetup = false },
                onSessionRejected = { showOfficeSetup = false; attendanceDate = null; showAttendanceVerify = false; showAttendanceRequests = false; showCheckinHelp = false; home = null; message = R.string.mobile_signin_error })
        } else if (showWorkplace && session != null) {
            MobileWorkplaceFloorScreen(SessionWorkplaceApi(session), verified.workplace,
                onBack = { showWorkplace = false },
                onSessionRejected = { showWorkplace = false; home = null; message = R.string.mobile_signin_error },
                onSearch = { showOfficeSearch = true }, onSetup = { showOfficeSetup = true })
        } else if (showTeams && session != null) {
            Lane6Teams(lane6Api(session, verified.workplace, verified.userId),
                onBack = { showTeams = false },
                onSessionRejected = { showTeams = false; home = null; message = R.string.mobile_signin_error })
        } else if (showDinaHub && session != null) {
            Lane6DinaHub(lane6Api(session, verified.workplace, verified.userId),
                onBack = { showDinaHub = false; refreshHome() },
                onSessionRejected = { showDinaHub = false; home = null; message = R.string.mobile_signin_error },
                onChat = { showDina = true },
                onAutomations = { showDinaAutomations = true },
                onKnowledge = { showDinaKnowledge = true },
                onFiles = { showDinaFiles = true },
                onDaybook = { showDinaDaybook = true })
        } else if (showDinaAutomations && session != null) {
            Lane6Automations(lane6Api(session, verified.workplace, verified.userId),
                onBack = { showDinaAutomations = false },
                onSessionRejected = { showDinaAutomations = false; home = null; message = R.string.mobile_signin_error },
                onOpen = { openAutomation = it })
        } else if (openAutomation != null && session != null) {
            Lane6AutomationScreen(lane6Api(session, verified.workplace, verified.userId),
                checkNotNull(openAutomation), onBack = { openAutomation = null },
                onSessionRejected = { openAutomation = null; home = null; message = R.string.mobile_signin_error })
        } else if (showDinaKnowledge && session != null) {
            Lane6KnowledgeScreen(lane6Api(session, verified.workplace, verified.userId),
                onBack = { showDinaKnowledge = false },
                onSessionRejected = { showDinaKnowledge = false; home = null; message = R.string.mobile_signin_error })
        } else if (showDinaFiles && session != null) {
            Lane6DinaFilesScreen(lane6Api(session, verified.workplace, verified.userId),
                onBack = { showDinaFiles = false },
                onSessionRejected = { showDinaFiles = false; home = null; message = R.string.mobile_signin_error })
        } else if (showDinaDaybook && session != null) {
            Lane6DaybookScreen(lane6Api(session, verified.workplace, verified.userId),
                onBack = { showDinaDaybook = false },
                onSessionRejected = { showDinaDaybook = false; home = null; message = R.string.mobile_signin_error })
        } else if (showAdminHub && session != null) {
            Lane6AdminHub(lane6Api(session, verified.workplace, verified.userId),
                // Tapping an area has to replace the hub, not set a flag the hub branch wins over.
                onBack = { showAdminHub = false }, onOpen = { adminArea = it; showAdminHub = false })
        } else if (adminArea != null && session != null) {
            Lane6AdminAreaScreen(lane6Api(session, verified.workplace, verified.userId),
                checkNotNull(adminArea), onBack = { adminArea = null; showAdminHub = true },
                onSessionRejected = { adminArea = null; home = null; message = R.string.mobile_signin_error })
        } else if (showDina && session != null) {
            MobileDina(session, verified.workplace, verified.userId, arabic,
                onBack = { showDina = false; refreshHome() },
                onSessionRejected = { showDina = false; home = null; message = R.string.mobile_signin_error })
        } else if (showNotifications && session != null) {
            MobileNotifications(session, verified.workplace, verified.userId,
                onBack = { showNotifications = false; refreshHome() },
                onOpenSection = { section ->
                    showNotifications = false
                    when(section) {
                        HomeSection.Leave -> showLeave = true
                        HomeSection.Approvals -> requests = RequestsRoute.Approvals
                        HomeSection.Payroll -> showPayroll = true
                        HomeSection.Attendance -> showAttendance = true
                        HomeSection.People -> showPeople = true
                        HomeSection.Documents -> showDocuments = true
                        else -> {}
                    }
                },
                onSessionRejected = { showNotifications = false; home = null; message = R.string.mobile_signin_error },
                onOpenRequests = { showNotifications = false; requests = it })
        } else if (personId != null && session != null) {
            MobilePersonRecord(peopleDocsApi(session), verified.workplace, verified.userId,
                checkNotNull(personId), onBack = { personId = null },
                onSessionRejected = { personId = null; home = null; message = R.string.mobile_signin_error })
        } else if (requests != null && session != null) {
            MobileRequestsHost(session, verified.workplace, verified.userId, checkNotNull(requests),
                onBack = { requests = null; refreshHome() },
                onSessionRejected = { requests = null; home = null; message = R.string.mobile_signin_error })
        } else if (showAccountSettings && session != null) {
            Lane6AccountScreen(lane6Api(session, verified.workplace, verified.userId),
                onBack = { showAccountSettings = false },
                onSessionRejected = { showAccountSettings = false; home = null; message = R.string.mobile_signin_error },
                onLanguage = onLanguage,
                onSignOutAll = { confirmSignOut = true },
                onBilling = { showAccountSettings = false; showAdminHub = false; adminArea = Lane6AdminAreaKey.Billing },
                onDeleted = {
                    // The account is gone on the server. Drop this device's session and go back to
                    // the sign-in screen; the server has already refused the next sign-in.
                    showAccountSettings = false; showProfile = false; showDocuments = false
                    showAttendance = false; showPeople = false; showLeave = false
                    requests = null; personId = null; showAdminHub = false; adminArea = null
                    home = null; email = ""; password = ""; emailTouched = false; passwordTouched = false
                    scope.launch {
                        try { withContext(Dispatchers.IO) { session.signOut() } }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { }
                    }
                })
        } else if (showProfile && verified.profileAllowed && session != null) {
            MobileProfile(session, verified.workplace, verified.userId, onBack = { refreshHome() }, onSessionRejected = {
                showProfile = false; showDocuments = false; showPeople = false; showLeave = false
                showAccountSettings = false; home = null; message = R.string.mobile_signin_error
            })
        } else if (showDocuments && verified.homeAllowed && HomeSection.Documents in verified.sections && session != null) {
            MobileDocuments(session, verified.workplace, verified.userId, onBack = { refreshHome() }, onSessionRejected = {
                showDocuments = false; home = null; message = R.string.mobile_signin_error
            })
        } else if (showPayroll && verified.homeAllowed && HomeSection.Payroll in verified.sections && session != null) {
            MobilePayroll(session, verified.workplace, verified.userId, onBack = { refreshHome() }, onSessionRejected = {
                showPayroll = false; home = null; message = R.string.mobile_signin_error
            })
        } else if (checkinKind != null && session != null) {
            MobileCheckin(session, verified.workplace, verified.userId, checkNotNull(checkinKind),
                onFinished = { checkinKind = null; refreshHome() },
                onCancel = { checkinKind = null },
                onSessionRejected = {
                    checkinKind = null; showAttendance = false; home = null; message = R.string.mobile_signin_error
                })
        } else if (showAttendance && verified.homeAllowed && HomeSection.Attendance in verified.sections && session != null) {
            MobileAttendance(session, verified.workplace, verified.userId, onBack = { refreshHome() }, onCheckin = { checkinKind = it }, onOpenDay = { attendanceDate = it }, canManage = verified.role in setOf("owner", "admin", "hr"), onVerify = { showAttendanceVerify = true }, onRequests = { showAttendanceRequests = true }, onHelp = { showCheckinHelp = true }, onSessionRejected = {
                showAttendance = false; showProfile = false; showDocuments = false; showPeople = false
                showLeave = false; home = null; message = R.string.mobile_signin_error
            })
        } else if (showPeople && verified.homeAllowed && HomeSection.People in verified.sections && session != null) {
            MobilePeople(session, verified.workplace, verified.userId, onBack = { refreshHome() }, onOpenPerson = { personId = it }, onSessionRejected = {
                showDocuments = false; showPeople = false; showLeave = false; home = null; message = R.string.mobile_signin_error
            })
        } else if (showLeave && verified.homeAllowed && HomeSection.Leave in verified.sections && session != null) {
            MobileLeave(session, verified.workplace, onBack = { refreshHome() }, onHistory = { requests = RequestsRoute.LeaveHistory }, onSessionRejected = {
                showLeave = false; home = null; message = R.string.mobile_signin_error
            })
        } else {
            Lane6HomeDashboardScreen(
                lane6Api(checkNotNull(session), verified.workplace, verified.userId),
                homeReload,
                onSessionRejected = { home = null; message = R.string.mobile_signin_error },
                onSection = { target ->
                    when (target) {
                        "leaves" -> showLeave = true
                        "approvals" -> requests = RequestsRoute.Approvals
                        "documents" -> showDocuments = true
                        "attendance" -> showAttendance = true
                        "payroll" -> showPayroll = true
                        "people" -> showPeople = true
                        "teams" -> showTeams = true
                        "dina" -> showDinaHub = true
                        else -> Unit
                    }
                },
                onCheckin = { checkinKind = it },
            )
            }
        }
        }
    } else {
    // Signed out, the sign-in screen is laid out to the screen: it must end where the web's ends.
    val signedOut = home == null && !busy && session != null && !mfaNeeded
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .then(if (signedOut) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(if (signedOut) 6.dp else 16.dp)) {
        // Signed in only: the sign-in screen carries the product's own wordmark instead of this bar.
        if (home != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), Modifier.weight(1f), style = FiveHrTheme.textStyles.itemTitle)
            TextButton(onClick = onLanguage, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (arabic) "EN" else stringResource(R.string.review_arabic))
            }
        }
        if (session == null) {
            if (readingConfig) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            else FiveCard { Text(stringResource(R.string.mobile_config_error)); Text(stringResource(R.string.mobile_config_detail)) }
        } else if (busy) {
            FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
        } else if (home == null && mfaNeeded) {
            Text(stringResource(R.string.mobile_mfa_title), style = FiveHrTheme.textStyles.screenTitle)
            Text(stringResource(R.string.mobile_mfa_detail), style = FiveHrTheme.textStyles.small)
            if (message != 0) Text(stringResource(message), color = FiveHrTheme.colors.failed)
            FiveCard {
                FiveField(stringResource(R.string.mobile_mfa_code), mfaCode,
                    { entered -> mfaCode = entered.filter { it.isDigit() }.take(6) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done))
                FivePrimaryButton(stringResource(R.string.mobile_mfa_verify), {
                    val submitted = mfaCode
                    mfaCode = ""; busy = true; message = 0
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { checkNotNull(session).submitMfa(submitted) }
                            mfaNeeded = false
                            load(checkNotNull(session))
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { message = R.string.mobile_mfa_invalid }
                        finally { busy = false }
                    }
                }, enabled = mfaCode.length == 6, disabledReason = stringResource(R.string.mobile_mfa_detail))
                FiveSecondaryButton(stringResource(R.string.mobile_mfa_cancel), {
                    mfaNeeded = false; mfaCode = ""; message = 0; busy = true
                    scope.launch {
                        try { withContext(Dispatchers.IO) { session?.signOut() } }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { message = R.string.mobile_revocation_unknown }
                        finally { busy = false }
                    }
                })
            }
        } else if (home == null) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // The web's sign-in page, in its own order and its own words.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.login_wordmark), contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.height(26.dp))
                    Spacer(Modifier.weight(1f))
                    Surface(onClick = onLanguage, shape = FiveHrTheme.shapes.control,
                        color = FiveHrTheme.colors.surface, border = androidx.compose.foundation.BorderStroke(1.dp, FiveHrTheme.colors.lineStrong)) {
                        Text(if (arabic) "English" else stringResource(R.string.review_arabic),
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = FiveHrTheme.textStyles.small)
                    }
                }
                val screenW = LocalConfiguration.current.screenWidthDp.dp
                Box(Modifier.width(screenW).offset(x = (-16).dp).weight(1f)) {
                    Image(painterResource(R.drawable.login_hero), contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Column(Modifier.align(if (arabic) Alignment.CenterStart else Alignment.CenterEnd).fillMaxWidth(0.52f).padding(start = 12.dp, end = 20.dp)) {
                        Text(stringResource(R.string.lane6_signin_hero_title), style = FiveHrTheme.textStyles.itemTitle)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.lane6_signin_hero_text), style = FiveHrTheme.textStyles.small)
                    }
                }
                Text(stringResource(R.string.lane6_signin_welcome), style = FiveHrTheme.textStyles.itemTitle)
                Text(stringResource(R.string.lane6_signin_sub), style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                if (message != 0) Text(stringResource(message), color = FiveHrTheme.colors.failed)
                FiveField(stringResource(R.string.lane6_field_email), email, { email = it; emailTouched = true },
                    error = if (emailTouched && !android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) stringResource(R.string.mobile_email_invalid) else null,
                    placeholder = stringResource(R.string.lane6_signin_email_ph),
                    fieldHeight = 40.dp,
                    leadingContent = { FiveGlyph("mail", Modifier.size(18.dp), FiveHrTheme.colors.textQuiet) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
                FiveField(stringResource(R.string.review_password), password, { password = it; passwordTouched = true },
                    error = if (passwordTouched && password.isEmpty()) stringResource(R.string.mobile_password_required) else null,
                    placeholder = stringResource(R.string.lane6_signin_password_ph),
                    fieldHeight = 40.dp,
                    leadingContent = { FiveGlyph("lock", Modifier.size(18.dp), FiveHrTheme.colors.textQuiet) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingContent = { FiveHrIconButton(if (show) "eye-off" else "eye",
                        stringResource(if (show) R.string.review_hide_password else R.string.review_show_password)) { show = !show } })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(rememberMe, { rememberMe = it }, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.lane6_signin_remember), Modifier.weight(1f), style = FiveHrTheme.textStyles.small)
                    TextButton(onClick = { lane6OpenWeb(context, "/login?forgot=1") }, modifier = Modifier.heightIn(min = 32.dp)) { Text(stringResource(R.string.review_forgot)) }
                }
                FivePrimaryButton(stringResource(R.string.review_sign_in), {
                    val submittedEmail = email.trim()
                    val submittedPassword = password
                    password = ""; passwordTouched = false; show = false; busy = true; message = 0
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { session.signIn(submittedEmail, submittedPassword, rememberMe) }
                            load(session)
                        } catch (e: CancellationException) { throw e }
                        catch (_: MfaRequired) { mfaNeeded = true; mfaCode = ""; message = 0 }
                        catch (failed: Exception) {
                            Telemetry.error(failed, TelemetryNames.AUTH_FAILED, "entry",
                                mapOf("stage" to "sign_in"))
                            withContext(Dispatchers.IO) { session.signOut() }
                            message = R.string.mobile_signin_error
                        } finally { busy = false }
                    }
                })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Text(stringResource(R.string.lane6_signin_new), style = FiveHrTheme.textStyles.small)
                    TextButton(onClick = { lane6OpenWeb(context, "/signup") }, modifier = Modifier.heightIn(min = 30.dp)) { Text(stringResource(R.string.lane6_signin_create)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = { lane6OpenWeb(context, "/terms") }, modifier = Modifier.heightIn(min = 32.dp)) { Text(stringResource(R.string.lane6_signin_terms)) }
                    TextButton(onClick = { lane6OpenWeb(context, "/privacy") }, modifier = Modifier.heightIn(min = 32.dp)) { Text(stringResource(R.string.lane6_signin_privacy)) }
                    TextButton(onClick = {
                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO,
                            android.net.Uri.parse("mailto:hello@thefive.space"))) }
                    }, modifier = Modifier.heightIn(min = 32.dp)) { Text(stringResource(R.string.lane6_signin_support)) }
                }
            }
        }
    }
    }
    if (confirmSignOut && session != null) FiveHrDangerConfirm(title = stringResource(R.string.settings_signout),
        question = stringResource(R.string.mobile_signout_question),
        confirmLabel = stringResource(R.string.settings_signout),
        keepLabel = stringResource(R.string.att_cancel), onKeep = { confirmSignOut = false },
        onConfirm = {
            confirmSignOut = false; busy = true; mfaNeeded = false; mfaCode = ""; showNotifications = false; showDina = false; unreadNotifications = 0; showProfile = false; showDocuments = false; showAttendance = false; showPeople = false; showLeave = false; showAccountSettings = false; requests = null; personId = null; showDinaHub = false; showDinaAutomations = false; showDinaKnowledge = false; showDinaFiles = false; showDinaDaybook = false; openAutomation = null; showAdminHub = false; adminArea = null; home = null; email = ""; password = ""; emailTouched = false; passwordTouched = false
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { runCatching { session?.let { MobilePush.forget(context, it) } } }
                    val revoked = withContext(Dispatchers.IO) { session.signOut() }
                    message = if (revoked) 0 else R.string.mobile_revocation_unknown
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { message = R.string.mobile_revocation_unknown }
                finally { busy = false }
            }
        })
}

/** The one screen a too-old build can show: why it stopped and where to get the new one. */
@Composable
private fun MobileUpdateRequired(updateUrl: String) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.mobile_update_title), style = FiveHrTheme.textStyles.screenTitle)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.mobile_update_detail), style = FiveHrTheme.textStyles.small)
        Spacer(Modifier.height(24.dp))
        FivePrimaryButton(stringResource(R.string.mobile_update_action), {
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse(updateUrl))) }
        })
    }
}
