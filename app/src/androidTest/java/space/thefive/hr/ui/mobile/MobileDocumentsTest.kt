package space.thefive.hr.mobile

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.json.JSONArray
import org.json.JSONObject
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.setReadyContent
import space.thefive.hr.ui.testText

class MobileDocumentsTest {
    @get:Rule val compose = createComposeRule()
    private val org = "verified-workplace"
    private val id = "00000000-0000-4000-8000-000000000020"
    private fun body(workplace: String = org) = JSONObject()
        .put("orgId",workplace).put("page",1).put("pageSize",25).put("hasMore",false)
        .put("items",JSONArray().put(JSONObject().put("id",id).put("name","Fixture document")
            .put("docType","contract").put("expiresAt","2026-01-01").put("status","expired").put("daysUntil",-1))).toString()
    private fun session(status: Int = 200, payload: String = body()): MobileSession {
        val auth = object : NativeAuth {
            override suspend fun signIn(email:String,password:String) = SessionTokens("fixture-access","fixture-refresh")
            override suspend fun refresh(refresh:String) = SessionTokens("fixture-access","fixture-refresh")
            override suspend fun revoke(tokens:SessionTokens) {}
            override suspend fun clearLocal() {}
        }
        val store = object : TokenStore {
            override fun read(): String? = null
            override fun save(refresh:String) {}
            override fun clear() {}
        }
        val transport = object : MeTransport {
            override suspend fun get(access:String,workplace:String?) = error("unexpected bootstrap")
            override suspend fun docs(access:String,workplace:String,page:Int): MobileHttpResult {
                assertEquals(org,workplace); assertEquals(1,page)
                return MobileHttpResult(status,payload)
            }
        }
        return MobileSession(auth,store,transport).also {
            runBlocking { it.signIn("fixture@example.invalid","fixture",false); it.selectWorkspace(org) }
        }
    }
    @Test fun listIsReadOnlyAndShowsExpiry() {
        val session = session()
        compose.setReadyContent { TestLocaleTheme { MobileDocuments(session,org,"user",{}, {}) } }
        val row = compose.onNodeWithTag("mobile-document-" + id)
        compose.waitUntil(20000) { runCatching { row.isDisplayed() }.getOrDefault(false) }
        row.assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText(testText(R.string.mobile_documents_expired),substring=true).assertExists()
    }
    @Test fun foreignWorkplaceIsHidden() {
        val session = session(payload=body("foreign"))
        compose.setReadyContent { TestLocaleTheme { MobileDocuments(session,org,"user",{}, {}) } }
        val error = compose.onNodeWithText(testText(R.string.mobile_unavailable),substring=true)
        compose.waitUntil(20000) { runCatching { error.isDisplayed() }.getOrDefault(false) }
        compose.onNodeWithTag("mobile-document-" + id).assertDoesNotExist()
    }
    @Test fun unauthorizedReturnsToSignIn() {
        val session = session(status=401)
        val rejected = java.util.concurrent.atomic.AtomicBoolean(false)
        compose.setReadyContent { TestLocaleTheme { MobileDocuments(session,org,"user",{}, { rejected.set(true) }) } }
        compose.waitUntil(20000) { rejected.get() }
        compose.onNodeWithTag("mobile-document-" + id).assertDoesNotExist()
    }
}
