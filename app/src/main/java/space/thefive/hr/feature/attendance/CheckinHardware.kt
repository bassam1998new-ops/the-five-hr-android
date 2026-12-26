package space.thefive.hr.feature.attendance

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import aws.smithy.kotlin.runtime.time.Instant as AwsInstant
import com.amplifyframework.auth.AWSCredentials
import com.amplifyframework.auth.AWSCredentialsProvider
import com.amplifyframework.auth.AWSTemporaryCredentials
import com.amplifyframework.auth.AuthException
import com.amplifyframework.core.Consumer
import com.amplifyframework.ui.liveness.model.FaceLivenessDetectionException
import com.amplifyframework.ui.liveness.ui.FaceLivenessDetector
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Validated single foreground GPS fix used for check-in / check-out preflight.
 */
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
)

/**
 * Outcome of reading a single foreground GPS fix without prompting for permissions.
 */
sealed interface LocationReadResult {
    data class Success(val fix: LocationFix) : LocationReadResult
    data object PermissionMissing : LocationReadResult
    data object CoarseOnly : LocationReadResult
    data object Unavailable : LocationReadResult
}

/**
 * Abstraction for reading a single foreground high-accuracy location fix.
 */
interface CheckinLocationProvider {
    suspend fun readCurrentFix(): LocationReadResult
}

/**
 * Fused Location Provider implementation enforcing Android 12+ fine-vs-coarse rules:
 * coarse-only permission is rejected as [LocationReadResult.CoarseOnly].
 */
class FusedCheckinLocationProvider(
    private val context: Context,
) : CheckinLocationProvider {

    @SuppressLint("MissingPermission")
    override suspend fun readCurrentFix(): LocationReadResult {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

        if (!fineGranted && !coarseGranted) {
            return LocationReadResult.PermissionMissing
        }
        if (!fineGranted) {
            return LocationReadResult.CoarseOnly
        }

        val fix = withTimeoutOrNull(LOCATION_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val cts = CancellationTokenSource()
                continuation.invokeOnCancellation { cts.cancel() }
                try {
                    LocationServices.getFusedLocationProviderClient(context)
                        .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .addOnSuccessListener { location ->
                            if (!continuation.isActive) return@addOnSuccessListener
                            val parsed = location?.let { loc ->
                                val lat = loc.latitude
                                val lng = loc.longitude
                                val accuracy = loc.accuracy.toDouble()
                                if (lat.isFinite() && lat in -90.0..90.0 &&
                                    lng.isFinite() && lng in -180.0..180.0 &&
                                    accuracy.isFinite() && accuracy >= 0.0
                                ) {
                                    LocationFix(
                                        latitude = lat,
                                        longitude = lng,
                                        accuracyMeters = accuracy,
                                    )
                                } else {
                                    null
                                }
                            }
                            continuation.resume(parsed)
                        }
                        .addOnFailureListener {
                            if (continuation.isActive) {
                                continuation.resume(null)
                            }
                        }
                        .addOnCanceledListener {
                            if (continuation.isActive) {
                                continuation.resume(null)
                            }
                        }
                } catch (_: SecurityException) {
                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
            }
        }
        return if (fix != null) {
            LocationReadResult.Success(fix)
        } else {
            LocationReadResult.Unavailable
        }
    }

    private companion object {
        const val LOCATION_TIMEOUT_MS = 10_000L
    }
}

/**
 * Ephemeral credentials provider handing server-issued temporary STS credentials to AWS Amplify
 * [FaceLivenessDetector] without ever persisting them locally.
 */
private class EphemeralLivenessCredentialsProvider(
    private val accessKeyId: String,
    private val secretAccessKey: String,
    private val sessionToken: String,
    private val expiration: AwsInstant,
) : AWSCredentialsProvider<AWSCredentials> {
    override fun fetchAWSCredentials(
        onSuccess: Consumer<AWSCredentials>,
        onError: Consumer<AuthException>,
    ) {
        onSuccess.accept(
            AWSTemporaryCredentials(
                accessKeyId,
                secretAccessKey,
                sessionToken,
                expiration,
            ),
        )
    }
}

/**
 * White-surface CameraX + ML Kit office QR scanner overlay.
 * Enforces single-shot capture, proper ImageProxy closure, and a >= 48dp Cancel button at logical start.
 */
@androidx.annotation.OptIn(markerClass = [ExperimentalGetImage::class])
@Composable
fun OfficeQrScannerOverlay(
    onCodeScanned: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val handled = remember { AtomicBoolean(false) }
    val disposed = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build(),
        )
    }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraUnavailable by remember { mutableStateOf(false) }

    BackHandler(onBack = onCancel)

    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            runCatching { cameraProvider?.unbindAll() }
            runCatching { scanner.close() }
            runCatching { executor.shutdown() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Surface)
            .padding(spacing.PageEdgePhone),
        verticalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.MinTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("att_qr_cancel"),
            ) {
                Text(
                    text = stringResource(R.string.att_cancel),
                    style = textStyles.buttonLabelDense,
                    color = FiveHrPalette.Brand,
                )
            }
        }

        Text(
            text = stringResource(R.string.att_hw_qr_title),
            style = textStyles.sectionTitle,
            color = FiveHrPalette.Brand,
        )
        Text(
            text = stringResource(R.string.att_hw_qr_hint),
            style = textStyles.body,
            color = FiveHrPalette.Ink,
        )

        if (cameraUnavailable) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(1.dp, FiveHrPalette.Brand),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.CardPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.att_hw_qr_unavailable),
                        style = textStyles.body,
                        color = FiveHrPalette.Failed,
                    )
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(2.dp, FiveHrPalette.Brand),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        val mainExecutor = ContextCompat.getMainExecutor(viewContext)
                        val previewView = PreviewView(viewContext).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        val providerFuture = ProcessCameraProvider.getInstance(viewContext)
                        providerFuture.addListener(
                            {
                                if (disposed.get()) return@addListener
                                runCatching {
                                    val provider = providerFuture.get()
                                    if (disposed.get()) return@addListener
                                    cameraProvider = provider
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    analysis.setAnalyzer(executor) { imageProxy: ImageProxy ->
                                        if (disposed.get() || handled.get()) {
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }
                                        val mediaImage = imageProxy.image
                                        if (mediaImage == null) {
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }
                                        val inputImage = InputImage.fromMediaImage(
                                            mediaImage,
                                            imageProxy.imageInfo.rotationDegrees,
                                        )
                                        runCatching {
                                            scanner.process(inputImage)
                                                .addOnSuccessListener { codes ->
                                                    if (disposed.get()) return@addOnSuccessListener
                                                    val raw = codes.firstOrNull()?.rawValue?.trim()
                                                    if (!raw.isNullOrEmpty() && handled.compareAndSet(false, true)) {
                                                        mainExecutor.execute {
                                                            if (!disposed.get()) {
                                                                onCodeScanned(raw)
                                                            }
                                                        }
                                                    }
                                                }
                                                .addOnCompleteListener {
                                                    imageProxy.close()
                                                }
                                        }.onFailure {
                                            imageProxy.close()
                                        }
                                    }
                                    val preview = Preview.Builder().build().also {
                                        it.setSurfaceProvider(previewView.surfaceProvider)
                                    }
                                    provider.unbindAll()
                                    if (disposed.get()) return@addListener
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        analysis,
                                    )
                                }.onFailure {
                                    if (!disposed.get()) {
                                        cameraUnavailable = true
                                    }
                                }
                            },
                            mainExecutor,
                        )
                        previewView
                    },
                )
            }
        }
    }
}

/**
 * White-surface AWS Amplify Face Liveness overlay.
 * Validates short-lived STS credentials before launching [FaceLivenessDetector] and guarantees
 * an error callback + reachable >= 48dp Cancel button so the user never gets stuck on a blank camera.
 */
@Composable
fun FaceLivenessOverlay(
    sessionId: String,
    region: String?,
    accessKeyId: String?,
    secretAccessKey: String?,
    sessionToken: String?,
    expiration: String?,
    onComplete: () -> Unit,
    onError: (String?) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val missingCredsMessage = stringResource(R.string.att_hw_liveness_credentials_missing)

    BackHandler(onBack = onCancel)

    val parsedExpiration = remember(expiration) {
        expiration?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { AwsInstant.fromIso8601(raw) }.getOrNull()
        }
    }
    val hasValidSession = sessionId.isNotBlank() &&
        !region.isNullOrBlank() &&
        !accessKeyId.isNullOrBlank() &&
        !secretAccessKey.isNullOrBlank() &&
        !sessionToken.isNullOrBlank() &&
        parsedExpiration != null

    if (!hasValidSession) {
        LaunchedEffect(sessionId, region, expiration) {
            onError(missingCredsMessage)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Surface)
            .padding(spacing.PageEdgePhone),
        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.MinTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("att_liveness_cancel"),
            ) {
                Text(
                    text = stringResource(R.string.att_cancel),
                    style = textStyles.buttonLabelDense,
                    color = FiveHrPalette.Brand,
                )
            }
        }

        Text(
            text = stringResource(R.string.att_hw_face_title),
            style = textStyles.sectionTitle,
            color = FiveHrPalette.Brand,
        )
        Text(
            text = stringResource(R.string.att_hw_face_hint),
            style = textStyles.small,
            color = FiveHrPalette.TextQuiet,
        )

        if (hasValidSession) {
            val credentialsProvider = remember(
                accessKeyId,
                secretAccessKey,
                sessionToken,
                parsedExpiration,
            ) {
                EphemeralLivenessCredentialsProvider(
                    accessKeyId = accessKeyId!!,
                    secretAccessKey = secretAccessKey!!,
                    sessionToken = sessionToken!!,
                    expiration = parsedExpiration!!,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(FiveHrPalette.Surface),
            ) {
                FaceLivenessDetector(
                    sessionId = sessionId,
                    region = region!!,
                    credentialsProvider = credentialsProvider,
                    onComplete = onComplete,
                    onError = { exception: FaceLivenessDetectionException ->
                        onError(exception.message)
                    },
                )
            }
        }
    }
}
