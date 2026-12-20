package space.thefive.hr.ui.mobile

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Saves what the phone shows at this step, at full screen size, for the CI artifact. */
internal object Screenshot {
    private val dir: File by lazy {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // The app's own files directory: adb cannot read Android/data on a modern
        // emulator, but a debuggable build lets the runner pull this with run-as.
        File(context.filesDir, "screens").apply { mkdirs() }
    }

    /** Kept for callers that still want a beat on screen before the next assertion. */
    fun hold(millis: Long = 0) {
        if (millis > 0) Thread.sleep(millis)
    }

    /**
     * Takes the device screen, not the Compose root. The root capture asserts when the
     * window it lives in is not a drawable layer, which is what failed on the emulator
     * before; the automation screenshot works for every screen, sheets and dialogs too.
     */
    fun capture(rule: ComposeContentTestRule, name: String) {
        rule.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap: Bitmap = instrumentation.uiAutomation?.takeScreenshot()
            ?: rule.onRoot().captureToImage().asAndroidBitmap()
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }
}
