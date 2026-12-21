package space.thefive.hr.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class Lane6SignupModelsTest {

    @Test fun countsTheLeadingZeroBitsOfAHash() {
        assertEquals(9, lane6LeadingZeroBits(byteArrayOf(0x00, 0x7F)))
        assertEquals(10, lane6LeadingZeroBits(byteArrayOf(0x00, 0x3F)))
        assertEquals(19, lane6LeadingZeroBits(byteArrayOf(0x00, 0x00, 0x10)))
        assertEquals(0, lane6LeadingZeroBits(byteArrayOf(0x80.toByte())))
        assertEquals(24, lane6LeadingZeroBits(byteArrayOf(0x00, 0x00, 0x00)))
    }

    /**
     * The solver is checked by hashing here, independently: the string the route's rule names
     * (nonce + ":" + solution), SHA-256, and the leading zero bits counted with BigInteger's own
     * bit length rather than the solver's counting function. A solver that agrees with itself
     * proves nothing.
     */
    @Test fun theSolverReturnsACounterThatActuallySatisfiesTheChallenge() {
        val nonce = "abc123"
        val difficulty = 10
        val counter = Lane6Sha256ChallengeSolver.solve(nonce, difficulty)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((nonce + ":" + counter).toByteArray(Charsets.UTF_8))
        val bits = digest.size * 8 - java.math.BigInteger(1, digest).bitLength()
        assertTrue("counter=$counter gives $bits leading zero bits, wanted $difficulty",
            bits >= difficulty)
    }

    @Test fun readsAnAttemptAndASession() {
        val attempt = Lane6SignupAttempt.parse(
            """{"ok":true,"attemptId":"a-1","attemptToken":"t-1","codeExpiresAt":"2026-12-21T09:00:00Z","retryAfterSeconds":30}""")
        assertEquals("a-1", attempt.attemptId)
        assertEquals("t-1", attempt.attemptToken)
        assertEquals(30, attempt.retryAfterSeconds)
        // The route's own completion body: userId beside the session, expiresAt in epoch seconds.
        val session = Lane6SignupSession.parse(JSONObject(
            """{"ok":true,"phase":"completed","userId":"u-1","session":""" +
            """{"accessToken":"at","refreshToken":"rt","expiresAt":1797000000}}"""))
        assertNotNull(session)
        assertEquals("u-1", session!!.userId)
        assertEquals("1797000000", session.expiresAt)
        // A completion without a session is not a signed-in person, so it parses to nothing.
        assertNull(Lane6SignupSession.parse(JSONObject("""{"ok":true,"userId":"u-1"}""")))
        assertNull(Lane6SignupSession.parse(JSONObject("""{"session":{"accessToken":"at"}}""")))
        assertNull(Lane6SignupSession.parse(null))
    }

    @Test fun aRefusalCarriesTheProductsOwnSentence() {
        val refusal = Lane6SignupRefusal.parse(
            """{"ok":false,"code":"code_invalid","attemptsRemaining":2,"message":"That code is not right."}""")
        assertNotNull(refusal)
        assertEquals("code_invalid", refusal!!.code)
        assertEquals("That code is not right.", refusal.message)
        assertEquals(2, refusal.attemptsRemaining)
        assertNull(Lane6SignupRefusal.parse("""{"ok":true}"""))
        // A lost draft race names the revision the server holds.
        val conflict = Lane6SignupRefusal.parse(
            """{"ok":false,"code":"revision_conflict","message":"x","revision":1}""")
        assertEquals(1, conflict!!.revision)
        assertNull(Lane6SignupRefusal.parse("not json"))
    }

    @Test fun theDraftCarriesTheFiveFactsAndTheThreeDefaults() {
        val draft = Lane6SignupProfile(
            accountType = "company",
            name = "  Bassam  ",
            workspaceName = " Villa ",
            country = "EG",
            teamSize = "11-50",
        ).draft()
        assertEquals("Bassam", draft.getString("displayName"))
        assertEquals("Villa", draft.getString("workspaceName"))
        assertEquals("EG", draft.getString("country"))
        assertEquals("11-50", draft.getString("teamSize"))
        // The questions deferred to the workspace card still have an answer in the draft.
        assertEquals("invite_later", draft.getString("invitationChoice"))
        assertEquals("explore", draft.getString("firstHelp"))
        assertEquals("other", draft.getString("orgKind"))
    }

    @Test fun theRoutesTextRuleRunsWhileThePersonTypes() {
        // The draft refuses these characters outright, so they never reach the field.
        assertEquals("Bassam", lane6SignupText("Bas\u200Bsam", 80))
        assertEquals("Villa", lane6SignupText("Villa\u202E", 80))
        assertEquals("abc", lane6SignupText("a\u0000b\uFEFFc", 80))
        // And the field stops where the route stops: 80 for a name or a workspace.
        assertEquals(80, lane6SignupText("x".repeat(200), 80).length)
    }

    @Test fun anAttemptInFlightComesBackAtItsOwnStep() {
        val progress = Lane6SignupProgress.parse(
            """{"ok":true,"phase":"verified","email":"a@b.co","revision":1,"draft":""" +
            """{"accountType":"company","displayName":"Bassam","workspaceName":"Villa",""" +
            """"country":"EG","teamSize":"11-50","firstHelp":"explore"}}""")
        assertEquals("verified", progress.phase)
        assertEquals("a@b.co", progress.email)
        assertEquals("Villa", progress.workspaceName)
        assertEquals("11-50", progress.teamSize)
        // A progress answer with no draft still tells the flow which step to restore.
        val bare = Lane6SignupProgress.parse("""{"ok":true,"phase":"code_sent"}""")
        assertEquals("code_sent", bare.phase)
        assertNull(bare.workspaceName)
    }
}
