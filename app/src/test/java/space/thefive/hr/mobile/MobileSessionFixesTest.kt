package space.thefive.hr.mobile

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

/** The three session killers the audit found, pinned so they cannot come back. */
class MobileSessionFixesTest {

    private fun me(orgId: String, workspaces: JSONArray) = JSONObject()
        .put("user", JSONObject().put("id", "11111111-2222-4333-8444-555555555555")
            .put("email", "person@example.invalid"))
        .put("orgId", orgId)
        .put("workspaces", workspaces)
        .put("capabilities", JSONObject().put("home", true))
        .put("aal", "aal1")
        .put("role", "employee")
        .toString()

    /** A person in two workspaces signs in to the one the session named, and is not refused. */
    @Test fun aPersonInTwoWorkspacesSignsInToTheNamedOne() {
        val workspaces = JSONArray()
            .put(JSONObject().put("id", "11111111-2222-4333-8444-555555555555").put("name", "Cairo"))
            .put(JSONObject().put("id", "22222222-2222-4333-8444-555555555555").put("name", "Alexandria"))
        val home = VerifiedHome.parse(me("22222222-2222-4333-8444-555555555555", workspaces))
        assertEquals("22222222-2222-4333-8444-555555555555", home.workplace)
        assertEquals("Alexandria", home.company)
    }

    /** The named workspace wins even when it is not the first one listed. */
    @Test fun theNamedWorkspaceWinsOverTheOrder() {
        val workspaces = JSONArray()
            .put(JSONObject().put("id", "22222222-2222-4333-8444-555555555555").put("name", "Alexandria"))
            .put(JSONObject().put("id", "11111111-2222-4333-8444-555555555555").put("name", "Cairo"))
        assertEquals("Cairo", VerifiedHome.parse(me("11111111-2222-4333-8444-555555555555", workspaces)).company)
    }

    /** A body far past the old 16 KB ceiling arrives whole. */
    @Test fun aLongBodyIsReadWhole() {
        val body = "x".repeat(200_000)
        assertEquals(200_000, readResponseBody(StringReader(body)).length)
    }

    /** A body at the ceiling is still a body; past it the read refuses instead of cutting. */
    @Test fun theCeilingIsRefusedRatherThanCut() {
        assertThrows(IllegalArgumentException::class.java) {
            readResponseBody(StringReader("y".repeat(MAX_RESPONSE_CHARS + 1)))
        }
        assertTrue(MAX_RESPONSE_CHARS > 1_000_000)
    }
}
