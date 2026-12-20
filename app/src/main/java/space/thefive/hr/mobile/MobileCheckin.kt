package space.thefive.hr.mobile

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.amplifyframework.auth.AWSCredentials
import com.amplifyframework.auth.AWSCredentialsProvider
import com.amplifyframework.auth.AWSTemporaryCredentials
import com.amplifyframework.auth.AuthException
import com.amplifyframework.core.Consumer
import com.amplifyframework.ui.liveness.model.FaceLivenessDetectionException
import com.amplifyframework.ui.liveness.ui.FaceLivenessDetector
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

internal enum class CheckinPhase { Ready, Location, Recovering, Qr, Face, Result }

/** The server's short-lived credentials, handed to the capture component as they arrive.
 * Nothing long-lived is stored, and the component never sees the app's own session. */
private class ServerCredentials(private val session: LivenessSession) : AWSCredentialsProvider<AWSCredentials> {
    override fun fetchAWSCredentials(onSuccess: Consumer<AWSCredentials>, onError: Consumer<AuthException>) {
        onSuccess.accept(AWSTemporaryCredentials(session.accessKeyId, session.secretAccessKey,
            session.sessionToken, aws.smithy.kotlin.runtime.time.Instant.fromIso8601(session.expiration.toString())))
    }
}

private suspend fun currentFix(context: Context): CheckinFix? = suspendCancellableCoroutine { continuation ->
    val client = LocationServices.getFusedLocationProviderClient(context)
    try {
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { location ->
                val fix = location?.let {
                    CheckinFix.of(it.latitude, it.longitude, it.accuracy.toDouble(), Instant.ofEpochMilli(it.time))
                }
                if (continuation.isActive) continuation.resume(fix)
            }
            .addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
    } catch(_: SecurityException) {
        if (continuation.isActive) continuation.resume(null)
    }
}

/** The camera analyser reads ImageProxy.image, which CameraX still marks experimental.
 * The opt-in is consumed here so callers do not inherit the marker. */
@androidx.annotation.OptIn(markerClass = [androidx.camera.core.ExperimentalGetImage::class])
@Composable
private fun QrScanner(onCode: (String) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val handled = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
    }
    DisposableEffect(Unit) {
        onDispose { scanner.close(); executor.shutdown() }
    }
    Column(Modifier.fillMaxSize().background(FiveHrTheme.colors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.mobile_checkin_qr_title), style = FiveHrTheme.textStyles.sectionTitle)
        Text(stringResource(R.string.mobile_checkin_qr_hint), style = FiveHrTheme.textStyles.small)
        AndroidView(modifier = Modifier.fillMaxWidth().weight(1f), factory = { view ->
            val preview = PreviewView(view).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
            val providerFuture = ProcessCameraProvider.getInstance(view)
            providerFuture.addListener({
                val provider = providerFuture.get()
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(executor) { image: ImageProxy ->
                    val media = image.image
                    if(media == null) { image.close(); return@setAnalyzer }
                    val input = InputImage.fromMediaImage(media, image.imageInfo.rotationDegrees)
                    scanner.process(input)
                        .addOnSuccessListener { codes ->
                            val value = codes.firstOrNull()?.rawValue
                            if(value != null && handled.compareAndSet(false, true)) onCode(value)
                        }
                        .addOnCompleteListener { image.close() }
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA,
                    Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }, analysis)
            }, ContextCompat.getMainExecutor(view))
            preview
        })
        FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), onCancel,
            modifier = Modifier.fillMaxWidth())
    }
}

@Composable
internal fun MobileCheckin(session: MobileSession, workplace: String, userId: String, kind: PunchKind,
    onFinished: () -> Unit, onCancel: () -> Unit, onSessionRejected: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember(workplace, userId) { mutableStateOf(CheckinPhase.Ready) }
    var assessment by remember(workplace, userId) { mutableStateOf<LocationAssessment?>(null) }
    var attempt by remember(workplace, userId) { mutableStateOf<AttemptStarted?>(null) }
    var outcome by remember(workplace, userId) { mutableStateOf<AttemptResult?>(null) }
    var error by remember(workplace, userId) { mutableIntStateOf(0) }
    var working by remember(workplace, userId) { mutableStateOf(false) }
    // A liveness failure ends the detector, so the screen needs its own state for it: without one
    // the person was left looking at a blank camera with no message and no way forward.
    var faceFailed by remember(workplace, userId) { mutableStateOf(false) }
    var retryId by remember(workplace, userId) { mutableStateOf(UUID.randomUUID().toString()) }

    val locationPermission = remember {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    var permissionGranted by remember { mutableStateOf(locationPermission) }
    // The permission dialog answers asynchronously; the phase is already Location, so nothing would
    // re-run the read. This counter is what resumes the check-in the moment the grant arrives.
    var resumeAfterPermission by remember(workplace, userId) { mutableIntStateOf(0) }
    // Android 12+ asks for coarse and fine together, and the person may grant only coarse.
    // A coarse fix is not precise enough for the office check, so it counts as refused here.
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        permissionGranted = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if(!permissionGranted) error = R.string.mobile_checkin_location_denied else resumeAfterPermission++
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted) phase = CheckinPhase.Qr else error = R.string.mobile_checkin_camera_denied
    }

    fun start(fix: CheckinFix?, redemption: String?) {
        if(working) return
        working = true
        error = 0
        faceFailed = false
        scope.launch {
            try {
                val request = AttemptStart(kind, fix, redemption, retryId, Instant.now())
                val response = session.startAttempt(request)
                when(response.status) {
                    200 -> {
                        val started = AttemptStarted.parse(response.body)
                        attempt = started
                        phase = if(started.liveness == null) CheckinPhase.Result else CheckinPhase.Face
                        if(started.liveness == null) outcome = AttemptResult(started.attemptId, "pending", "processing")
                    }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    409 -> error = R.string.mobile_checkin_not_live
                    429 -> error = R.string.mobile_rate_limited
                    else -> error = R.string.mobile_unavailable
                }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { error = R.string.mobile_unavailable }
            finally { working = false }
        }
    }

    fun checkLocation() {
        if(!permissionGranted) {
            askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION))
            return
        }
        if(working) return
        working = true
        error = 0
        scope.launch {
            try {
                val fix = currentFix(context)
                if(fix == null) { error = R.string.mobile_checkin_location_missing; assessment = null; return@launch }
                val response = session.checkinLocation(fix)
                when(response.status) {
                    200 -> {
                        val verdict = LocationAssessment.parse(response.body)
                        assessment = verdict
                        if(verdict.inside) { working = false; start(fix, null); return@launch }
                        phase = CheckinPhase.Recovering
                    }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    429 -> error = R.string.mobile_rate_limited
                    else -> error = R.string.mobile_unavailable
                }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { error = R.string.mobile_unavailable }
            finally { working = false }
        }
    }

    fun validateCode(code: String) {
        if(working) return
        working = true
        error = 0
        scope.launch {
            try {
                val response = session.officeCode(code, kind)
                when(response.status) {
                    200 -> {
                        val redemption = OfficeRedemption.parse(response.body)
                        working = false
                        start(null, redemption.redemptionId)
                        return@launch
                    }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_checkin_qr_invalid
                    429 -> error = R.string.mobile_rate_limited
                    else -> error = R.string.mobile_unavailable
                }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { error = R.string.mobile_checkin_qr_invalid }
            finally { working = false }
        }
    }

    fun finishAttempt(started: AttemptStarted) {
        scope.launch {
            try {
                when(session.confirmAttempt(started.attemptId).status) {
                    200 -> Unit
                    401 -> { onSessionRejected(); return@launch }
                    else -> { error = R.string.mobile_checkin_not_live; return@launch }
                }
                val committed = session.commitAttempt(started.attemptId)
                when(committed.status) {
                    200 -> {
                        val row = org.json.JSONObject(committed.body).getJSONObject("outcome")
                        outcome = AttemptResult(row.getString("attemptId"), row.getString("status"),
                            if(row.isNull("reason")) null else row.optString("reason"))
                        phase = CheckinPhase.Result
                    }
                    401 -> onSessionRejected()
                    else -> error = R.string.mobile_unavailable
                }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { error = R.string.mobile_unavailable }
        }
    }

    // The landing screen explains the steps first; the location read starts when they tap Start.
    LaunchedEffect(workplace, userId, phase) { if(phase == CheckinPhase.Location) checkLocation() }
    LaunchedEffect(resumeAfterPermission) { if(resumeAfterPermission > 0) checkLocation() }

    // A failed liveness ends that attempt: the AWS session is single use, so the way back is a new
    // attempt with a new client retry id, starting from the location check again.
    fun retryAfterFailure() {
        if(working) return
        retryId = UUID.randomUUID().toString()
        attempt = null
        outcome = null
        faceFailed = false
        error = 0
        phase = CheckinPhase.Location
    }
    BackHandler { onCancel() }

    FiveHrScreenScaffold(topBar = { FiveHrTopBar(stringResource(R.string.mobile_checkin_title), onCancel) },
        bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets)) {
            when(phase) {
                CheckinPhase.Ready -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(if(kind == PunchKind.In) R.string.mobile_attendance_check_in else R.string.mobile_attendance_check_out),
                        style = FiveHrTheme.textStyles.screenTitle)
                    FiveCard {
                        Text(stringResource(R.string.mobile_checkin_ready_body), style = FiveHrTheme.textStyles.body)
                        listOf(R.string.mobile_checkin_ready_step1, R.string.mobile_checkin_ready_step2,
                            R.string.mobile_checkin_ready_step3).forEach { step ->
                            Text(stringResource(step), style = FiveHrTheme.textStyles.small,
                                color = FiveHrTheme.colors.textQuiet)
                        }
                    }
                    FivePrimaryButton(stringResource(R.string.mobile_checkin_start),
                        { error = 0; phase = CheckinPhase.Location },
                        modifier = Modifier.fillMaxWidth().testTag("mobile-checkin-start"))
                    FiveSecondaryButton(stringResource(R.string.mobile_checkin_back_home), onCancel)
                }
                CheckinPhase.Qr -> QrScanner({ code -> validateCode(code) }, { phase = CheckinPhase.Recovering })
                CheckinPhase.Face -> {
                    val liveness = attempt?.liveness
                    if (liveness == null) Column(Modifier.fillMaxSize()) {
                        FiveHrStatePanel(StatePanelState.Error, stringResource(R.string.mobile_unavailable))
                    } else if (faceFailed) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(if(kind == PunchKind.In) R.string.mobile_checkin_verifying_in
                            else R.string.mobile_checkin_verifying_out),
                            style = FiveHrTheme.textStyles.screenTitle)
                        FiveHrStatePanel(StatePanelState.Error, stringResource(R.string.mobile_checkin_face_failed))
                        FivePrimaryButton(stringResource(R.string.mobile_checkin_face_retry),
                            { retryAfterFailure() }, modifier = Modifier.fillMaxWidth())
                        FiveSecondaryButton(stringResource(R.string.mobile_checkin_scan_office), {
                            askCamera.launch(Manifest.permission.CAMERA)
                        }, modifier = Modifier.fillMaxWidth())
                        FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), onCancel,
                            modifier = Modifier.fillMaxWidth())
                    } else Column(Modifier.fillMaxSize().background(FiveHrTheme.colors.surface)) {
                        FaceLivenessDetector(
                            sessionId = liveness.sessionId,
                            region = liveness.region,
                            credentialsProvider = ServerCredentials(liveness),
                            onComplete = { attempt?.let { finishAttempt(it) } },
                            onError = { _: FaceLivenessDetectionException ->
                                faceFailed = true
                                error = R.string.mobile_checkin_face_failed
                            })
                    }
                }
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(if(kind == PunchKind.In) R.string.mobile_checkin_verifying_in
                        else R.string.mobile_checkin_verifying_out),
                        style = FiveHrTheme.textStyles.screenTitle)
                    Text(stringResource(R.string.mobile_checkin_verifying_body), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.textQuiet)
                    // The prototype's progress card: what is being checked, what is already
                    // confirmed, and one way out that leaves nothing half-done.
                    FiveCard {
                        CheckinStep(stringResource(R.string.mobile_checkin_step_location),
                            if(assessment != null) CheckinStepState.Done
                            else if(working) CheckinStepState.Working else CheckinStepState.Waiting)
                        CheckinStep(stringResource(R.string.mobile_checkin_step_qr),
                            if(attempt != null) CheckinStepState.Done
                            else if(phase == CheckinPhase.Qr) CheckinStepState.Working else CheckinStepState.Waiting)
                        if(attempt != null) {
                            HorizontalDivider(color = FiveHrTheme.colors.lineRow)
                            CheckinRow(stringResource(R.string.mobile_checkin_workplace), stringResource(R.string.mobile_checkin_workplace_main))
                            CheckinRow(stringResource(R.string.mobile_checkin_attendance),
                                stringResource(if(kind == PunchKind.In) R.string.mobile_attendance_check_in else R.string.mobile_attendance_check_out))
                            CheckinRow(stringResource(R.string.mobile_checkin_recorded_at),
                                java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")))
                        }
                        Text(stringResource(R.string.mobile_checkin_secure), style = FiveHrTheme.textStyles.small,
                            color = FiveHrTheme.colors.textQuiet)
                    }
                    if(error != 0) Text(stringResource(error), color = FiveHrTheme.colors.failed)
                    FiveSecondaryButton(stringResource(R.string.mobile_checkin_cancel_verification), onCancel)
                    if(phase == CheckinPhase.Recovering) FiveCard {
                        Text(stringResource(R.string.mobile_checkin_location_recovery), style = FiveHrTheme.textStyles.sectionTitle)
                        assessment?.let { verdict ->
                            Text(stringResource(R.string.mobile_checkin_location_detail,
                                verdict.accuracyM?.toInt()?.toString() ?: "?",
                                verdict.requiredAccuracyM?.toInt()?.toString() ?: "?"),
                                style = FiveHrTheme.textStyles.small)
                        }
                        FivePrimaryButton(stringResource(R.string.mobile_checkin_retry_gps), { phase = CheckinPhase.Location; checkLocation() },
                            modifier = Modifier.fillMaxWidth())
                        FiveSecondaryButton(stringResource(R.string.mobile_checkin_scan_office), {
                            askCamera.launch(Manifest.permission.CAMERA)
                        }, modifier = Modifier.fillMaxWidth())
                        FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), onCancel,
                            modifier = Modifier.fillMaxWidth())
                    }
                    if(phase == CheckinPhase.Result) FiveCard {
                        val result = outcome
                        Text(stringResource(when {
                            result?.counted == true -> R.string.mobile_checkin_counted
                            result?.pending == true -> R.string.mobile_attendance_pending_not_counted
                            else -> R.string.mobile_checkin_not_counted
                        }), style = FiveHrTheme.textStyles.sectionTitle)
                        FivePrimaryButton(stringResource(R.string.mobile_checkin_done), onFinished,
                            modifier = Modifier.fillMaxWidth().testTag("mobile-checkin-done"))
                    }
                }
            }
        }
    }
}

private enum class CheckinStepState { Waiting, Working, Done }

@Composable
private fun CheckinStep(label: String, state: CheckinStepState) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when(state) {
            CheckinStepState.Done -> FiveGlyph("check", Modifier.size(18.dp), FiveHrTheme.colors.done)
            CheckinStepState.Working -> FiveGlyph("clock", Modifier.size(18.dp), FiveHrTheme.colors.brand)
            CheckinStepState.Waiting -> FiveGlyph("clock", Modifier.size(18.dp), FiveHrTheme.colors.textQuiet)
        }
        Text(label, style = FiveHrTheme.textStyles.body)
    }
}

@Composable
private fun CheckinRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
        Text(value, style = FiveHrTheme.textStyles.small)
    }
}
