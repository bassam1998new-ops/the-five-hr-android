package space.thefive.hr.ui.mobile

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import space.thefive.hr.mobile.MeTransport
import space.thefive.hr.mobile.MobileHttpResult
import space.thefive.hr.mobile.MobileSession
import space.thefive.hr.mobile.NativeAuth
import space.thefive.hr.mobile.SessionTokens
import space.thefive.hr.mobile.TokenStore

/** A signed-in session on fixture data, for a screen that needs one to render. */
internal fun fixtureSession(org: String = "11111111-2222-4333-8444-555555555555"): MobileSession {
    val auth = object : NativeAuth {
        override suspend fun signIn(email: String, password: String) =
            SessionTokens("fixture-access", "fixture-refresh")
        override suspend fun refresh(refresh: String) = SessionTokens("fixture-access", "fixture-refresh")
        override suspend fun revoke(tokens: SessionTokens) {}
        override suspend fun clearLocal() {}
    }
    val store = object : TokenStore {
        override fun read(): String? = null
        override fun save(refresh: String) {}
        override fun clear() {}
    }
    val transport = object : MeTransport {
        override suspend fun get(access: String, workplace: String?) = MobileHttpResult(200, "{}")

        /** The account screen names its own route, so the fixture answers that one too. */
        override suspend fun call(access: String, workplace: String, path: String, method: String,
            body: String?, idempotencyKey: String?): MobileHttpResult =
            if (path == "/api/mobile/v1/account") MobileHttpResult(200, account(org))
            else MobileHttpResult(404, "")
    }
    return MobileSession(auth, store, transport).also {
        runBlocking {
            it.signIn("fixture@example.invalid", "fixture", false)
            it.selectWorkspace(org)
        }
    }
}

/** The account read lane 7 built, as the screen parses it. */
private fun account(org: String): String = JSONObject().put("orgId", org).put("role", "employee")
    .put("user", JSONObject().put("id", "fixture-user").put("name", "Fixture person")
        .put("email", "fixture@example.invalid"))
    .put("company", JSONObject().put("name", "Fixture company"))
    .put("mfa", JSONObject().put("enrolled", false))
    .put("sessions", JSONArray().put(JSONObject().put("id", "session-1").put("device", "Pixel 7")
        .put("lastSeenAt", "2026-12-21T00:10:00Z").put("current", true)))
    .toString()
