package space.thefive.hr.mobile

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class MobileSessionTest {
    private class Store : TokenStore {
        var value: String? = null
        override fun read() = value
        override fun save(refresh: String) { value = refresh }
        override fun clear() { value = null }
    }
    private class Auth : NativeAuth {
        var refreshes = 0
        var failRevoke = false
        var cleared = false
        override suspend fun signIn(email: String, password: String) = SessionTokens("old", "initial")
        override suspend fun refresh(refresh: String): SessionTokens {
            refreshes++
            return SessionTokens("new", "rotated")
        }
        override suspend fun revoke(tokens: SessionTokens) { if (failRevoke) error("offline") }
        override suspend fun clearLocal() { cleared = true }
    }
    @Test fun concurrent401sRefreshOnlyOnce() = runTest {
        val auth = Auth()
        val store = Store()
        val both = CompletableDeferred<Unit>()
        var oldRequests = 0
        val transport = object : MeTransport {
            override suspend fun get(access: String, workplace: String?): MobileHttpResult {
                if (access == "old") {
                    oldRequests++
                    if (oldRequests == 2) both.complete(Unit)
                    both.await()
                    return MobileHttpResult(401, "")
                }
                return MobileHttpResult(200, "{}")
            }
        }
        val session = MobileSession(auth, store, transport)
        session.signIn("fake@example.invalid", "fake", true)
        val first = async { session.me() }
        val second = async { session.me() }
        assertEquals(200, first.await().status)
        assertEquals(200, second.await().status)
        assertEquals(1, auth.refreshes)
        assertEquals("rotated", store.value)
    }
    @Test fun meAndLeaveShareRefreshAndVerifiedWorkspace() = runTest {
        val auth = Auth()
        val store = Store()
        val both = CompletableDeferred<Unit>()
        var oldRequests = 0
        val transport = object : MeTransport {
            private suspend fun respond(access: String, workplace: String?): MobileHttpResult {
                assertEquals("own-org", workplace)
                if (access == "old") {
                    oldRequests++
                    if (oldRequests == 2) both.complete(Unit)
                    both.await()
                    return MobileHttpResult(401, "")
                }
                return MobileHttpResult(200, "{}")
            }
            override suspend fun get(access: String, workplace: String?) = respond(access, workplace)
            override suspend fun leave(access: String, workplace: String) = respond(access, workplace)
        }
        val session = MobileSession(auth, store, transport)
        session.signIn("fake@example.invalid", "fake", true)
        assertTrue(runCatching { session.leave() }.isFailure)
        session.selectWorkspace("own-org")
        val first = async { session.me() }
        val second = async { session.leave() }
        assertEquals(200, first.await().status)
        assertEquals(200, second.await().status)
        assertEquals(1, auth.refreshes)
    }

    @Test fun leaveResponseCannotSurviveWorkspaceSwitch() = runTest {
        val auth = Auth()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val transport = object : MeTransport {
            override suspend fun get(access: String, workplace: String?) = MobileHttpResult(200, "{}")
            override suspend fun leave(access: String, workplace: String): MobileHttpResult {
                started.complete(Unit)
                release.await()
                return MobileHttpResult(200, "{}")
            }
        }
        val session = MobileSession(auth, Store(), transport)
        session.signIn("fake@example.invalid", "fake", false)
        session.selectWorkspace("own-org")
        val stale = async { runCatching { session.leave() } }
        started.await()
        session.selectWorkspace("other-org")
        release.complete(Unit)
        assertTrue(stale.await().isFailure)
    }

    @Test fun approvalsUseVerifiedWorkspaceAndSharedRefresh() = runTest {
        val auth = Auth()
        val store = Store()
        val both = CompletableDeferred<Unit>()
        var oldRequests = 0
        val transport = object : MeTransport {
            private suspend fun respond(access: String, workplace: String?): MobileHttpResult {
                assertEquals("own-org", workplace)
                if (access == "old") {
                    oldRequests++
                    if (oldRequests == 2) both.complete(Unit)
                    both.await()
                    return MobileHttpResult(401, "")
                }
                return MobileHttpResult(200, "{}")
            }
            override suspend fun get(access: String, workplace: String?) = respond(access, workplace)
            override suspend fun approvals(access: String, workplace: String) = respond(access, workplace)
        }
        val session = MobileSession(auth, store, transport)
        session.signIn("fake@example.invalid", "fake", true)
        assertTrue(runCatching { session.approvals() }.isFailure)
        session.selectWorkspace("own-org")
        val first = async { session.me() }
        val second = async { session.approvals() }
        assertEquals(200, first.await().status)
        assertEquals(200, second.await().status)
        assertEquals(1, auth.refreshes)
    }

    @Test fun signOutClearsTokensEvenWhenOffline() = runTest {
        val auth = Auth().apply { failRevoke = true }
        val store = Store()
        val session = MobileSession(auth, store, object : MeTransport {
            override suspend fun get(access: String, workplace: String?) = MobileHttpResult(200, "{}")
        })
        session.signIn("fake@example.invalid", "fake", true)
        assertNotNull(store.value)
        assertFalse(session.signOut())
        assertNull(store.value)
        assertTrue(auth.cleared)
        assertTrue(runCatching { session.me() }.isFailure)
    }
    @Test fun missingOrInsecureConfigFailsClosed() {
        val key = "sb_publishable_fixture"
        val api = "https://staging.thefive.space"
        val auth = "https://supabase-staging.preview.thefive.space"
        val hosts = MobileHosts("staging.thefive.space", "supabase-staging.preview.thefive.space")
        assertTrue(runCatching { MobileConfig.parse("", auth, key, hosts) }.isFailure)
        assertTrue(runCatching { MobileConfig.parse(api, auth, "", hosts) }.isFailure)
        assertTrue(runCatching { MobileConfig.parse("http://staging.thefive.space", auth, key, hosts) }.isFailure)
        assertTrue(runCatching { MobileConfig.parse(api, "http://supabase-staging.preview.thefive.space", key, hosts) }.isFailure)
        assertTrue(runCatching { MobileConfig.parse("https://thefive.space", auth, key, hosts) }.isFailure)
        assertEquals(api, MobileConfig.parse(api, auth, key, hosts).api)
    }

    /** The flavor picks the hosts, so a build pointed at another environment fails closed. */
    @Test fun anotherEnvironmentsHostsAreRefused() {
        val key = "sb_publishable_fixture"
        val production = MobileHosts("hr.thefive.space", "voszttqkdosyqqdfgvnu.supabase.co")
        val stagingApi = "https://staging.thefive.space"
        val stagingAuth = "https://supabase-staging.preview.thefive.space"
        assertTrue(runCatching { MobileConfig.parse(stagingApi, stagingAuth, key, production) }.isFailure)
        assertTrue(runCatching {
            MobileConfig.parse("https://hr.thefive.space", stagingAuth, key, production)
        }.isFailure)
        val productionConfig = MobileConfig.parse("https://hr.thefive.space",
            "https://voszttqkdosyqqdfgvnu.supabase.co", key, production)
        assertEquals("https://hr.thefive.space", productionConfig.api)
        assertEquals("https://voszttqkdosyqqdfgvnu.supabase.co", productionConfig.auth)
    }

    @Test fun theServerCanRaiseTheMinimumBuild() {
        val key = "sb_publishable_fixture"
        val hosts = MobileHosts("staging.thefive.space", "supabase-staging.preview.thefive.space")
        val config = MobileConfig.parse("https://staging.thefive.space",
            "https://supabase-staging.preview.thefive.space", key, hosts,
            minSupportedVersion = 7, updateUrl = "https://play.google.com/store/apps/details?id=space.thefive.hr")
        assertEquals(7, config.minSupportedVersion)
        assertEquals("https://play.google.com/store/apps/details?id=space.thefive.hr", config.updateUrl)
        assertEquals(0, MobileConfig.parse("https://staging.thefive.space",
            "https://supabase-staging.preview.thefive.space", key, hosts).minSupportedVersion)
        // An update link that is not https is refused rather than opened.
        assertTrue(runCatching {
            MobileConfig.parse("https://staging.thefive.space",
                "https://supabase-staging.preview.thefive.space", key, hosts,
                updateUrl = "http://evil.example/app.apk")
        }.isFailure)
    }
}
