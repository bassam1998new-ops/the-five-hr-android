package space.thefive.hr.mobile

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** The project the phone signs in to, read from the server that serves its API.
 *
 * A build no longer has to carry the Supabase project URL and anon key: it can name only the
 * API, and the API answers the two public strings its own browser clients already get. Nothing
 * here is a secret — the anon key is what row-level security is written against — and nothing
 * here is trusted beyond the two hosts this build's flavor already accepts.
 *
 * The same answer can carry `minSupportedVersion` and `updateUrl`: a build older than that
 * number stops at a blocking update screen instead of failing screen by screen.
 */
internal fun fetchMobileConfig(api: String, hosts: MobileHosts = MobileHosts.current): MobileConfig {
    val connection = URL(api.trimEnd('/') + "/api/mobile/v1/config").openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/json")
        // The config call happens before there is a session, so it names the build by hand.
        connection.setRequestProperty("X-App-Version", AppVersion.header)
        require(connection.responseCode == 200)
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        return MobileConfig.parse(
            api,
            json.getString("supabaseUrl"),
            json.getString("supabaseAnonKey"),
            hosts,
            minSupportedVersion = json.optInt("minSupportedVersion", 0),
            updateUrl = json.optString("updateUrl").takeIf { it.isNotBlank() },
        )
    } finally {
        connection.disconnect()
    }
}
