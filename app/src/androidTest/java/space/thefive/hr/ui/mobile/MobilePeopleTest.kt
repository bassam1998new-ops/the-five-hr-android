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
import space.thefive.hr.ui.awaitVisible
import space.thefive.hr.ui.setReadyContent
import space.thefive.hr.ui.testText

class MobilePeopleTest {
    @get:Rule val compose = createComposeRule()
    private val org = "verified-workplace"
    private val id = "00000000-0000-4000-8000-000000000020"
    private val tag = "mobile-person-" + id

    private fun person(directory: Boolean = false, detail: Boolean = false) = JSONObject()
        .put("id",id).put("name","Fixture colleague").put("position","Designer")
        .put("department","Design").put("branch",JSONObject.NULL).apply {
            if(!directory) put("status","active")
            if(detail) put("startDate","2024-10-01")
        }
    private fun list(directory: Boolean = false, workspace: String = org) = JSONObject()
        .put("orgId",workspace).put("scope",if(directory) "directory" else "all")
        .put("page",1).put("pageSize",25).put("canOpenDetail",!directory)
        .put("items",JSONArray().put(person(directory))).put("hasMore",false).toString()

    private fun session(transport: MeTransport): MobileSession {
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
        return MobileSession(auth,store,transport).also {
            runBlocking { it.signIn("fixture@example.invalid","fixture",false); it.selectWorkspace(org) }
        }
    }

    @Test fun connectedListOpensFreshReadOnlyDetailAndReturns() {
        var detailRequests=0
        var listRequests=0
        val session=session(object:MeTransport {
            override suspend fun get(access:String,workplace:String?) = error("unexpected bootstrap")
            override suspend fun people(access:String,workplace:String,page:Int):MobileHttpResult {
                assertEquals(org,workplace); assertEquals(1,page); listRequests++
                return MobileHttpResult(200,list())
            }
            override suspend fun person(access:String,workplace:String,id:String):MobileHttpResult {
                assertEquals(org,workplace); assertEquals(this@MobilePeopleTest.id,id); detailRequests++
                return MobileHttpResult(200,JSONObject().put("orgId",org).put("item",person(detail=true)).toString())
            }
        })
        compose.setReadyContent { TestLocaleTheme { MobilePeople(session,org,"fixture-user",{}, {}) } }
        val row=compose.onNodeWithTag(tag)
        compose.waitUntil(20000){runCatching{row.isDisplayed()}.getOrDefault(false)}
        row.assertHasClickAction().performClick()
        compose.awaitVisible(testText(R.string.profile_hire_date)).assertIsDisplayed()
        compose.onNodeWithContentDescription(testText(R.string.people_back)).performClick()
        compose.waitUntil(20000){runCatching{row.isDisplayed()}.getOrDefault(false)}
        compose.runOnIdle { assertEquals(1,detailRequests); assertEquals(2,listRequests) }
    }

    @Test fun directoryOnlyNeverOffersEmployeeDetail() {
        val session=session(object:MeTransport {
            override suspend fun get(access:String,workplace:String?) = error("unexpected bootstrap")
            override suspend fun people(access:String,workplace:String,page:Int) = MobileHttpResult(200,list(directory=true))
            override suspend fun person(access:String,workplace:String,id:String) = error("directory must not fetch detail")
        })
        compose.setReadyContent { TestLocaleTheme { MobilePeople(session,org,"fixture-user",{}, {}) } }
        compose.awaitVisible(testText(R.string.mobile_people_directory_only)).assertIsDisplayed()
        compose.onNodeWithTag(tag).assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText(testText(R.string.mobile_people_active)).assertDoesNotExist()
    }

    @Test fun foreignWorkspaceResponseIsNeverDisplayed() {
        val session=session(object:MeTransport {
            override suspend fun get(access:String,workplace:String?) = error("unexpected bootstrap")
            override suspend fun people(access:String,workplace:String,page:Int) = MobileHttpResult(200,list(workspace="foreign"))
        })
        compose.setReadyContent { TestLocaleTheme { MobilePeople(session,org,"fixture-user",{}, {}) } }
        compose.awaitVisible(testText(R.string.mobile_unavailable)).assertIsDisplayed()
        compose.onNodeWithTag(tag).assertDoesNotExist()
        compose.onNodeWithText("Fixture colleague").assertDoesNotExist()
    }
}
