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

    /** Holds the screen still long enough for the runner's screencap loop to catch it. */
    fun hold(millis: Long = 20000) {
        Thread.sleep(millis)
    }

    fun capture(rule: ComposeContentTestRule, name: String) {
        rule.waitForIdle()
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }
}
