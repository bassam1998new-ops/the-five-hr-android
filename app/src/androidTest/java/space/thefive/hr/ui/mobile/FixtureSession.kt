package space.thefive.hr.ui.mobile

import kotlinx.coroutines.runBlocking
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
    }
    return MobileSession(auth, store, transport).also {
        runBlocking {
            it.signIn("fixture@example.invalid", "fixture", false)
            it.selectWorkspace(org)
        }
    }
}
