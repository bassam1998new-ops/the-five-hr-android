package space.thefive.hr.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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

import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.foundation.layout.width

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
            .then(if (signedOut) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(if (signedOut) 0.dp else 16.dp),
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
            // A port of the web's auth_entrySignin component: its own numbers, its own colours.
            val gs = androidx.compose.ui.text.font.FontFamily(
                androidx.compose.ui.text.font.Font(R.font.gs_regular, androidx.compose.ui.text.font.FontWeight.Normal),
                androidx.compose.ui.text.font.Font(R.font.gs_medium, androidx.compose.ui.text.font.FontWeight.Medium),
                androidx.compose.ui.text.font.Font(R.font.gs_semibold, androidx.compose.ui.text.font.FontWeight.SemiBold),
                androidx.compose.ui.text.font.Font(R.font.gs_bold, androidx.compose.ui.text.font.FontWeight.Bold))
            // Cairo as the web loads it: a real instance per weight, not one variable file for all four.
            val cairo = androidx.compose.ui.text.font.FontFamily(
                androidx.compose.ui.text.font.Font(R.font.cairo_400, androidx.compose.ui.text.font.FontWeight.Normal),
                androidx.compose.ui.text.font.Font(R.font.cairo_600, androidx.compose.ui.text.font.FontWeight.SemiBold),
                androidx.compose.ui.text.font.Font(R.font.cairo_700, androidx.compose.ui.text.font.FontWeight.Bold))
            val family = if (arabic) cairo else gs
            val pageBg = androidx.compose.ui.graphics.Color(0xFFF2F4FB)
            val ink = androidx.compose.ui.graphics.Color(0xFF171C35)
            val muted = androidx.compose.ui.graphics.Color(0xFF4B5368)
            val brand = androidx.compose.ui.graphics.Color(0xFF0011A8)
            val line = androidx.compose.ui.graphics.Color(0xFFD8DDEB)
            val onBrand = androidx.compose.ui.graphics.Color(0xFFF9FAFB)
            WebPortFrame(412f, pageBg) {
            Column(Modifier.fillMaxWidth().background(pageBg).verticalScroll(rememberScrollState())) {
                // auth_entryBrandTop + auth_entryHero
                Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)) {
                    Image(painterResource(R.drawable.login_wordmark), contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.align(Alignment.Center).height(24.dp))
                    Box(Modifier.align(if (arabic) Alignment.CenterStart else Alignment.CenterEnd)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .background(androidx.compose.ui.graphics.Color.White)
                            .border(1.dp, line, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .clickable { onLanguage() }) {
                        Text(if (arabic) "English" else stringResource(R.string.review_arabic),
                            Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontFamily = family, color = ink))
                    }
                }
                // .auth_entryHero: aspect-ratio 1, width 100%, the image as a background at 100% 100%
                Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                    Image(painterResource(R.drawable.login_hero), contentDescription = null,
                        contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                    // .auth_entryHeroCopy: width 51%, padding 0 3%, start 46% (RTL: end 46%), 48% down
                    Column(Modifier.align(if (arabic) Alignment.CenterStart else Alignment.CenterEnd).fillMaxWidth(0.51f).padding(horizontal = 3.dp)
                            .onSizeChanged { android.util.Log.i("HeroCopy", "column w=" + it.width) }) {
                        Text(stringResource(R.string.lane6_signin_hero_title),
                            onTextLayout = { tl -> android.util.Log.i("HeroCopy", "title lines=" + tl.lineCount + " w=" + tl.size.width + " h=" + tl.size.height + " fs=" + tl.layoutInput.style.fontSize) },
                            style = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, lineHeight = 21.6.sp, fontFamily = family,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, letterSpacing = (-0.034).em,
                                color = androidx.compose.ui.graphics.Color(0xFF111B60)))
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.lane6_signin_hero_text),
                            style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 17.7.sp, fontFamily = family,
                                color = androidx.compose.ui.graphics.Color(0xFF323C66)))
                    }
                }
                // auth_entryAuthMain: 32px top, clamp(16,5vw,32) sides
                Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 8.dp)) {
                    Text(stringResource(R.string.lane6_signin_welcome),
                        style = androidx.compose.ui.text.TextStyle(fontSize = 32.sp, lineHeight = 46.sp, fontFamily = family, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            letterSpacing = (-0.022).em, color = ink))
                    Text(stringResource(R.string.lane6_signin_sub),
                        Modifier.padding(top = 2.dp),
                        style = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontFamily = family, color = muted))
                    Spacer(Modifier.height(20.dp))
                    if (message != 0) Text(stringResource(message), color = FiveHrTheme.colors.failed)
                    PortField(stringResource(R.string.lane6_field_email), email, { email = it; emailTouched = true },
                        stringResource(R.string.lane6_signin_email_ph), "mail", family,
                        error = if (emailTouched && !android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) stringResource(R.string.mobile_email_invalid) else null,
                        keyboardType = KeyboardType.Email)
                    Spacer(Modifier.height(15.dp))
                    PortField(stringResource(R.string.review_password), password, { password = it; passwordTouched = true },
                        stringResource(R.string.lane6_signin_password_ph), "lock", family,
                        error = if (passwordTouched && password.isEmpty()) stringResource(R.string.mobile_password_required) else null,
                        keyboardType = KeyboardType.Password, imeAction = ImeAction.Done,
                        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                        trailing = { FiveHrIconButton(if (show) "eye-off" else "eye",
                            stringResource(if (show) R.string.review_hide_password else R.string.review_show_password)) { show = !show } })
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(16.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                .background(if (rememberMe) brand else androidx.compose.ui.graphics.Color.White)
                                .border(1.dp, if (rememberMe) brand else line, androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                .clickable { rememberMe = !rememberMe },
                            contentAlignment = Alignment.Center) {
                            if (rememberMe) FiveGlyph("check", Modifier.size(10.dp), onBrand)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.lane6_signin_remember),
                            style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFamily = family, color = ink))
                        Spacer(Modifier.weight(1f))
                        Text(stringResource(R.string.review_forgot),
                            Modifier.clickable { lane6OpenWeb(context, "/login?forgot=1") },
                            style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFamily = family, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = brand))
                    }
                    Spacer(Modifier.height(20.dp))
                    Box(Modifier.fillMaxWidth().height(34.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .background(brand).clickable {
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
                                        Telemetry.error(failed, TelemetryNames.AUTH_FAILED, "entry", mapOf("stage" to "sign_in"))
                                        withContext(Dispatchers.IO) { session.signOut() }
                                        message = R.string.mobile_signin_error
                                    } finally { busy = false }
                                }
                            },
                        contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.review_sign_in),
                            style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFamily = family, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = onBrand))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.lane6_signin_new),
                            style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFamily = family, color = muted))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.lane6_signin_create),
                            Modifier.clickable { lane6OpenWeb(context, "/signup") },
                            style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFamily = family, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = brand))
                    }
                }
                // auth_entryFoot
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.Center) {
                    Text(stringResource(R.string.lane6_signin_terms), Modifier.clickable { lane6OpenWeb(context, "/terms") }.padding(horizontal = 4.dp, vertical = 12.dp),
                        style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFamily = family, color = muted))
                    Text(stringResource(R.string.lane6_signin_privacy), Modifier.clickable { lane6OpenWeb(context, "/privacy") }.padding(horizontal = 4.dp, vertical = 12.dp),
                        style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFamily = family, color = muted))
                    Text(stringResource(R.string.lane6_signin_support), Modifier.clickable {
                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO,
                            android.net.Uri.parse("mailto:hello@thefive.space"))) }
                    }.padding(horizontal = 4.dp, vertical = 12.dp),
                        style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFamily = family, color = muted))
                }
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

/** auth_entryField + auth_entryControl + auth_entryInput, in the web's own numbers. */
@Composable
private fun PortField(label: String, value: String, onValueChange: (String) -> Unit, placeholder: String,
                      glyph: String, family: androidx.compose.ui.text.font.FontFamily, error: String? = null, keyboardType: KeyboardType = KeyboardType.Text,
                      imeAction: ImeAction = ImeAction.Next,
                      visualTransformation: VisualTransformation = VisualTransformation.None,
                      trailing: (@Composable () -> Unit)? = null) {
    val ink = androidx.compose.ui.graphics.Color(0xFF171C35)
    val muted = androidx.compose.ui.graphics.Color(0xFF4B5368)
    val line = androidx.compose.ui.graphics.Color(if (error != null) 0xFFAA312C else 0xFFD8DDEB)
    val icon = androidx.compose.ui.graphics.Color(0xFF4E5157)
    Column {
        Text(label, style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFamily = family, color = muted))
        Spacer(Modifier.height(7.dp))
        Box(Modifier.fillMaxWidth().height(36.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                .background(androidx.compose.ui.graphics.Color.White)
                .border(1.dp, line, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))) {
            FiveGlyph(glyph, Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(16.dp), icon)
            Box(Modifier.fillMaxSize().padding(start = 32.dp, end = if (trailing != null) 40.dp else 12.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontFamily = family, color = muted))
                BasicTextField(value = value, onValueChange = onValueChange, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontFamily = family, color = ink),
                    cursorBrush = SolidColor(androidx.compose.ui.graphics.Color(0xFF0011A8)),
                    visualTransformation = visualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
                    modifier = Modifier.fillMaxWidth())
            }
            if (trailing != null) Box(Modifier.align(Alignment.CenterEnd).size(36.dp), contentAlignment = Alignment.Center) { trailing() }
        }
        if (error != null) Text(error, Modifier.padding(top = 4.dp),
            style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = androidx.compose.ui.graphics.Color(0xFFAA312C)))
    }
}

/** The web's own field: 44dp tall, icon inside, placeholder until it has a value. */
@Composable
private fun SignInField(label: String, value: String, onValueChange: (String) -> Unit, placeholder: String,
                        glyph: String, error: String? = null, keyboardType: KeyboardType = KeyboardType.Text,
                        imeAction: ImeAction = ImeAction.Next,
                        visualTransformation: VisualTransformation = VisualTransformation.None,
                        trailing: (@Composable () -> Unit)? = null) {
    val c = FiveHrTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = FiveHrTheme.textStyles.smallBold, color = c.text)
        Row(Modifier.fillMaxWidth().height(44.dp).clip(FiveHrTheme.shapes.control)
                .border(1.dp, if (error != null) c.failed else c.lineStrong, FiveHrTheme.shapes.control)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            FiveGlyph(glyph, Modifier.size(18.dp), c.textQuiet)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(placeholder, style = FiveHrTheme.textStyles.body, color = c.textQuiet)
                BasicTextField(value = value, onValueChange = onValueChange, singleLine = true,
                    textStyle = FiveHrTheme.textStyles.body.copy(color = c.text),
                    cursorBrush = SolidColor(c.brand), visualTransformation = visualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
                    modifier = Modifier.fillMaxWidth())
            }
            trailing?.invoke()
        }
    }
}

/** The web's links are text, not buttons: no 48dp touch floor to stretch the page. */
@Composable
private fun SignInLink(text: String, onClick: () -> Unit) {
    Text(text, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.brand,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 3.dp))
}

/**
 * The port's one scale factor. The page is laid out in the web's own coordinate space (its design
 * width, every dp and sp as written in the web's CSS), then the whole thing is shrunk uniformly to
 * fit the device: never wider than the screen, never taller than the usable height. Proportions stay
 * exactly the web's; only the size changes. A taller phone lands at 1.0 and the page is untouched.
 */
@Composable
private fun WebPortFrame(designWidthDp: Float, bg: androidx.compose.ui.graphics.Color, content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(bg),
        contentAlignment = Alignment.TopCenter) {
        val availW = maxWidth.value
        val availH = maxHeight.value
        val widthFit = if (availW > 0f) availW / designWidthDp else 1f
        // Width only: the page fills the screen edge to edge, exactly as the web's page does.
        // A shorter screen scrolls; it does not shrink into margins.
        val fit = widthFit
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * fit, d.fontScale)
        ) {
            androidx.compose.foundation.layout.Box(Modifier.width(designWidthDp.dp)) { content() }
        }
    }
}
