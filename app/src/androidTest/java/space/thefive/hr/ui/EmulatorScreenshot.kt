package space.thefive.hr.ui

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue

private const val SCREENSHOT_DIR = "/sdcard/Download/fivehr"
private val VALID_FILENAME_REGEX = Regex("^[a-zA-Z0-9_-]+$")

/**
 * Waits for Compose UI and animations to settle, captures a PNG screenshot via
 * `UiAutomation.executeShellCommand` into `/sdcard/Download/fivehr/$fileName.png`,
 * and asserts that the captured file is non-empty (`size > 0`).
 */
fun captureEmulatorScreenshot(
    compose: ComposeTestRule,
    fileName: String,
) {
    require(VALID_FILENAME_REGEX.matches(fileName)) {
        "Screenshot fileName must match [a-zA-Z0-9_-]+, got: $fileName"
    }

    compose.waitForIdle()
    SystemClock.sleep(250L)
    compose.waitForIdle()

    val targetPath = "$SCREENSHOT_DIR/$fileName.png"
    executeShellCommandSync("mkdir -p $SCREENSHOT_DIR")
    executeShellCommandSync("screencap -p $targetPath")
    val sizeOutput = executeShellCommandSync("stat -c%s $targetPath")
    val sizeBytes = sizeOutput.trim().toLongOrNull() ?: 0L
    assertTrue(
        "Expected non-empty screenshot at $targetPath, stat returned '$sizeOutput'",
        sizeBytes > 0L,
    )
}

private fun executeShellCommandSync(command: String): String {
    val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    return ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
        input.readBytes().toString(Charsets.UTF_8)
    }
}
