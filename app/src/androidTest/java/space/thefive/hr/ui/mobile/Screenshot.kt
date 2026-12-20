package space.thefive.hr.ui.mobile

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Saves what the phone shows at this step, at full screen size, for the CI artifact. */
internal object Screenshot {
    /**
     * The runner pulls this directory. It lives on shared storage because the file has to
     * survive the app being reinstalled, and because a screenshot of the device is a shell
     * job: `screencap` writes it as the shell user, so nothing depends on run-as or on the
     * test process still holding the app open when the runner comes to collect.
     */
    private const val EXTERNAL = "/sdcard/Download/fivehr"

    private val dir: File by lazy {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.filesDir, "screens").apply { mkdirs() }
    }

    /** Kept for callers that still want a beat on screen before the next assertion. */
    fun hold(millis: Long = 0) {
        if (millis > 0) Thread.sleep(millis)
    }

    /** Runs a shell command through the instrumentation and waits for it to finish. */
    private fun shell(command: String) {
        val fd: ParcelFileDescriptor =
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
    }

    /**
     * Takes the device screen twice over: `screencap` to shared storage, which is what the
     * runner pulls, and the automation bitmap into the app's own files for a device-side
     * look. Neither reads the Compose root, which is what asserted "Failed to capture a
     * node to bitmap" on the emulator.
     */
    fun capture(rule: ComposeContentTestRule, name: String) {
        rule.waitForIdle()
        // A frame can be blank if screencap lands between composition and the first draw.
        Thread.sleep(1200)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        shell("mkdir -p $EXTERNAL")
        shell("screencap -p $EXTERNAL/$name.png")
        runCatching {
            val bitmap: Bitmap = instrumentation.uiAutomation?.takeScreenshot()
                ?: rule.onRoot().captureToImage().asAndroidBitmap()
            dir.mkdirs()
            File(dir, "$name.png").outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
    }
}
