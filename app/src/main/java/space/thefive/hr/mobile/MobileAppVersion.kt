package space.thefive.hr.mobile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import space.thefive.hr.BuildConfig

/** What this build tells every server it talks to, so an error can be pinned to one build.
 *
 * `X-App-Version: 1.0.0+12` is the versionName from version.properties plus the versionCode
 * Play uses, so the two cannot drift apart in a log line.
 */
internal object AppVersion {
    val header: String = BuildConfig.VERSION_NAME + "+" + BuildConfig.VERSION_CODE

    /** Where a too-old build sends the person: the server's link when it gives one, else the listing. */
    fun updateUrl(serverUrl: String?): String =
        serverUrl?.takeIf { it.isNotBlank() }
            ?: ("https://play.google.com/store/apps/details?id=" + BuildConfig.APPLICATION_ID)
}

/** Set when this build is older than the API still accepts.
 *
 * The server says so twice: in the config answer at start-up, and with a 426 on any request.
 * Either way the app stops at a blocking update screen instead of showing a wall of failures.
 */
internal object UpdateGate {
    var required by mutableStateOf(false)
}
