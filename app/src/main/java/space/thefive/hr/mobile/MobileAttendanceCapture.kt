package space.thefive.hr.mobile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlin.coroutines.resume
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/** The phone's own fix, for a pin that starts where the person is standing. */
internal suspend fun currentLatLng(context: Context): Pair<Double, Double>? =
    suspendCancellableCoroutine { continuation ->
        val client = LocationServices.getFusedLocationProviderClient(context)
        try {
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { location ->
                    if (continuation.isActive) {
                        continuation.resume(location?.let { it.latitude to it.longitude })
                    }
                }
                .addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
        } catch (_: SecurityException) {
            if (continuation.isActive) continuation.resume(null)
        }
    }

/**
 * A pin, the phone's way: a pad the pin is dragged across, two numbers that can be typed, and the
 * phone's own fix to start from. The window is about 400 m across, which is the scale a checkpoint
 * radius lives at; the map link is there to check the answer against the real world.
 */
@Composable
internal fun AttendancePinPicker(lat: Double, lng: Double, onChange: (Double, Double) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val anchorLat = remember { lat }
    val anchorLng = remember { lng }
    val span = 0.004
    val x = ((lng - anchorLng) / span + 0.5).coerceIn(0.0, 1.0)
    val y = (0.5 - (lat - anchorLat) / span).coerceIn(0.0, 1.0)
    var permission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permission = granted
        if (granted) {
            scope.launch {
                currentLatLng(context)?.let { onChange(it.first, it.second) }
            }
        }
    }
    fun move(nx: Float, ny: Float) {
        val newLng = anchorLng + (nx - 0.5) * span
        val newLat = anchorLat + (0.5 - ny) * span
        onChange(newLat.coerceIn(-90.0, 90.0), newLng.coerceIn(-180.0, 180.0))
    }
    var pad by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(200.dp).background(FiveHrTheme.colors.groupSurface,
            FiveHrTheme.shapes.card).border(1.dp, FiveHrTheme.colors.line, FiveHrTheme.shapes.card)
            .testTag("att2-pin-pad")
            .pointerInput(anchorLat, anchorLng) {
                detectDragGestures(
                    onDragStart = { pad = Offset(it.x / size.width, it.y / size.height) },
                    onDrag = { change, _ ->
                        pad = Offset((change.position.x / size.width).coerceIn(0f, 1f),
                            (change.position.y / size.height).coerceIn(0f, 1f))
                        move(pad.x, pad.y)
                    })
            }) {
            val lineColour = FiveHrTheme.colors.line
            val pinColour = FiveHrTheme.colors.brand
            Canvas(Modifier.fillMaxSize()) {
                val step = size.width / 6f
                var line = step
                while (line < size.width) {
                    drawLine(lineColour, Offset(line, 0f), Offset(line, size.height), 1f)
                    line += step
                }
                line = step
                while (line < size.height) {
                    drawLine(lineColour, Offset(0f, line), Offset(size.width, line), 1f)
                    line += step
                }
                val cx = size.width * pad.x
                val cy = size.height * pad.y
                drawCircle(pinColour, 10f, Offset(cx, cy))
                drawCircle(pinColour, 22f, Offset(cx, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            }
            Text(stringResource(R.string.att2_pin_drag), Modifier.align(Alignment.BottomCenter)
                .padding(8.dp), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FiveSecondaryButton(stringResource(R.string.att2_pin_here), {
                if (permission) {
                    scope.launch { currentLatLng(context)?.let { onChange(it.first, it.second) } }
                } else ask.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }, Modifier.weight(1f))
            FiveSecondaryButton(stringResource(R.string.att2_pin_check), {
                runCatching {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("geo:$lat,$lng?q=$lat,$lng")))
                }
            }, Modifier.weight(1f))
        }
    }
}

/**
 * One spot photo, from the camera the app already carries.
 *
 * The bytes come back in memory as the camera's own JPEG, so nothing is written to the phone's
 * storage and nothing needs a provider. The caller sends them and gets the spot's new state back.
 */
@Composable
internal fun SpotCamera(onCaptured: (ByteArray) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED)
    }
    var failure by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) failure = true
    }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    Column(Modifier.fillMaxSize().background(FiveHrTheme.colors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.att2_spot_title), style = FiveHrTheme.textStyles.sectionTitle)
        Text(stringResource(R.string.att2_spot_body), style = FiveHrTheme.textStyles.small)
        if (failure) FiveHrMessage(stringResource(R.string.att2_spot_camera_denied), MessageTone.Attention)
        if (granted) {
            AndroidView(modifier = Modifier.fillMaxWidth().weight(1f), factory = { view ->
                val preview = PreviewView(view).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                val future = ProcessCameraProvider.getInstance(view)
                future.addListener({
                    val provider = future.get()
                    val still = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                    capture = still
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA,
                        Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) },
                        still)
                }, ContextCompat.getMainExecutor(view))
                preview
            })
            FivePrimaryButton(stringResource(R.string.att2_spot_take), {
                val still = capture ?: return@FivePrimaryButton
                still.takePicture(ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val buffer = image.planes.firstOrNull()?.buffer
                            val bytes = buffer?.let { plane ->
                                ByteArray(plane.remaining()).also { plane.get(it) }
                            }
                            image.close()
                            if (bytes != null && bytes.isNotEmpty()) onCaptured(bytes) else failure = true
                        }
                        override fun onError(exception: ImageCaptureException) {
                            failure = true
                        }
                    })
            }, modifier = Modifier.fillMaxWidth())
        }
        FiveSecondaryButton(stringResource(R.string.att_cancel), onCancel, modifier = Modifier.fillMaxWidth())
    }
}
