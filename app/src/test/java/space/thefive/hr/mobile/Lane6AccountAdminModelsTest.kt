package space.thefive.hr.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class Lane6AccountAdminModelsTest {
    private val org = "org-1"
    private val person = "22222222-2222-2222-2222-222222222222"

    private fun account(body: String = """{"orgId":"$org","role":"hr","language":"ar",""" +
        """"user":{"id":"$person","name":"Bassam","email":"bassam@example.com"},""" +
        """"company":{"name":"Villa","plan":"growth","seats":25,"usedSeats":18},""" +
        """"mfa":{"enrolled":true},"canManageBilling":false,""" +
        """"sessions":[{"id":"s1","device":"Pixel","lastSeenAt":"2026-12-20T08:00:00Z","current":true},""" +
        """{"id":"s2","device":"Laptop"}]}"""): String = body

    @Test fun readsTheAccountPage() {
        val parsed = Lane6Account.parse(account(), org)
        assertEquals("Bassam", parsed.name)
        assertEquals("hr", parsed.role)
        assertEquals("ar", parsed.language)
        assertEquals("growth", parsed.plan)
        assertEquals(18, parsed.usedSeats)
        assertTrue(parsed.mfaEnrolled)
        assertFalse(parsed.canManageBilling)
        assertEquals(2, parsed.sessions.size)
        assertTrue(parsed.sessions[0].current)
        assertFalse(parsed.sessions[1].current)
        assertNull(parsed.sessions[1].lastSeenAt)
    }

    @Test fun rejectsAnotherWorkspaceAndAnUnknownLanguage() {
        assertThrows(IllegalArgumentException::class.java) {
            Lane6Account.parse(account().replace("\"orgId\":\"$org\"", "\"orgId\":\"org-2\""), org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Lane6Account.parse(account().replace("\"language\":\"ar\"", "\"language\":\"fr\""), org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Lane6Account.parse(account().replace("\"id\":\"s1\"", "\"id\":\"has space\""), org)
        }
    }

    @Test fun aPasswordIsCheckedForShapeNotForStrength() {
        assertEquals(space.thefive.hr.R.string.lane6_account_password_current_missing,
            lane6PasswordProblem("newpassword1", ""))
        assertEquals(space.thefive.hr.R.string.lane6_account_password_short,
            lane6PasswordProblem("short", "oldpassword1"))
        assertEquals(space.thefive.hr.R.string.lane6_account_password_same,
            lane6PasswordProblem("oldpassword1", "oldpassword1"))
        assertNull(lane6PasswordProblem("a-long-new-one", "oldpassword1"))
        assertEquals("ABCD EFGH IJKL", lane6SecretGroups("abcdefghijkl"))
    }

    @Test fun readsTheSecondFactorState() {
        val off = Lane6Mfa.parse("""{"orgId":"$org","enrolled":false,"secret":null,""" +
            """"otpauth":null,"recoveryCodesLeft":0}""", org)
        assertFalse(off.enrolled)
        assertNull(off.secret)
        val enrolling = Lane6Mfa.parse("""{"orgId":"$org","enrolled":false,"secret":"JBSWY3DP",""" +
            """"otpauth":"otpauth://totp/TheFiveHR:bassam","recoveryCodesLeft":8}""", org)
        assertEquals("JBSWY3DP", enrolling.secret)
        assertEquals(8, enrolling.recoveryCodesLeft)
    }

    @Test fun readsAnAdminAreaWithItsFilters() {
        val area = Lane6AdminArea.parse("""{"orgId":"$org","title":"Audit","note":"Who did what",""" +
            """"searchable":true,"canWrite":false,""" +
            """"filters":[{"id":"payroll","label":"Payroll","count":3}],""" +
            """"rows":[{"id":"a1","title":"Bassam approved a run","subtitle":"Payroll",""" +
            """"value":null,"status":"approved","glyph":"payroll"}]}""", org)
        assertEquals("Audit", area.title)
        assertTrue(area.searchable)
        assertFalse(area.canWrite)
        assertEquals("payroll", area.filters.single().id)
        assertEquals(3, area.filters.single().count)
        assertEquals("approved", area.rows.single().status)
    }

    @Test fun anAreaWithAnUnknownTargetIsRefusedOnlyWhereItMatters() {
        assertThrows(IllegalArgumentException::class.java) {
            Lane6AdminArea.parse("""{"orgId":"$org","rows":[{"id":"a1","title":"x"},{"id":"a1","title":"y"}]}""", org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Lane6HomeDashboard.parse("""{"orgId":"$org","attention":[{"id":"x","title":"t","target":"nowhere"}]}""", org)
        }
    }

    @Test fun aRowKeepsTheSecondLineWhenTheWebHasOneAndStaysBareWhenItDoesNot() {
        val area = Lane6AdminArea.parse("""{"orgId":"$org","title":"Tasks","rows":[""" +
            """{"id":"t1","title":"Fix the rota","subtitle":"Bassam, Dina",""" +
            """"detail":"  Needs the new shift pattern first.  "},""" +
            """{"id":"t2","title":"Send the contract","subtitle":"Bassam"}]}""", org)
        assertEquals("Needs the new shift pattern first.", area.rows[0].detail)
        assertNull(area.rows[1].detail)
        assertNull(Lane6AdminRow.parse(JSONObject("""{"id":"t3","title":"x","detail":"   "}""")).detail)
    }

    @Test fun aFieldRowCarriesTheSlugAndAContentRowDoesNot() {
        val area = Lane6AdminArea.parse("""{"orgId":"$org","title":"Company","rows":[""" +
            """{"id":"c1","title":"Legal name","key":"legal_name","value":"Villa Ltd"},""" +
            """{"id":"c2","title":"Bassam","subtitle":"HR"}]}""", org)
        assertEquals("legal_name", area.rows[0].fieldKey)
        assertNull(area.rows[1].fieldKey)
        assertEquals("tax_id",
            Lane6AdminRow.parse(JSONObject("""{"id":"c3","title":"Tax ID","fieldKey":"tax_id"}""")).fieldKey)
    }

    @Test fun thePageDeclaresTheOpsAndTheSheetDrawsThem() {
        val area = Lane6AdminArea.parse("""{"orgId":"$org","title":"Company","canWrite":true,""" +
            """"form":{"name":"Villa","legalName":"Villa Ltd"},""" +
            """"writes":[{"id":"company.update","label":"Edit company","target":"page","fields":[""" +
            """{"name":"name","label":"Name","type":"text","required":true,"present":true,"max":500},""" +
            """{"name":"legalName","label":"Legal name","type":"text","present":true,"max":500},""" +
            """{"name":"currency","label":"Currency","type":"choice","options":["EGP","SAR"]}]}],""" +
            """"rows":[{"id":"name","title":"Name","key":"name","value":"Villa",""" +
            """"actions":["company.update"]}]}""", org)
        val op = area.writes.single()
        assertEquals("company.update", op.id)
        assertEquals("Edit company", op.label)
        assertEquals("page", op.target)
        assertEquals(3, op.fields.size)
        val name = op.fields.first { it.name == "name" }
        assertTrue(name.required)
        assertTrue(name.present)
        assertEquals(500, name.max)
        val currency = op.fields.first { it.name == "currency" }
        assertTrue(currency.isChoice)
        assertEquals(listOf("EGP", "SAR"), currency.options)
        // The starting values come with the page, so a body can carry every present key.
        assertEquals("Villa Ltd", area.form["legalName"])
        assertEquals(listOf("company.update"), area.rows.single().actions)
    }

    @Test fun aRowTakesItsOpsAsIdsOrAsObjects() {
        val rows = Lane6AdminArea.parse("""{"orgId":"$org","title":"Tasks","rows":[""" +
            """{"id":"t1","title":"x","actions":["task.complete","task.reassign"]},""" +
            """{"id":"t2","title":"y","actions":[{"id":"task.complete"}]},""" +
            """{"id":"t3","title":"z"}]}""", org).rows
        assertEquals(listOf("task.complete", "task.reassign"), rows[0].actions)
        assertEquals(listOf("task.complete"), rows[1].actions)
        assertTrue(rows[2].actions.isEmpty())
    }

    @Test fun aCarriedFieldIsSentButNeverDrawn() {
        val op = Lane6WriteOp.parse(JSONObject("""{"id":"company.update","label":"Edit company",""" +
            """"target":"page","fields":[""" +
            """{"name":"name","label":"Name","type":"text","required":true,"present":true,"max":500},""" +
            """{"name":"expectedCurrency","label":"Currency","type":"text","present":true,"carried":true,"max":500}]}"""))
        assertEquals(2, op.fields.size)
        val currency = op.fields.first { it.name == "expectedCurrency" }
        assertTrue(currency.carried)
        assertTrue(currency.present)
        // A declaration that does not carry the flag behaves exactly as before.
        assertFalse(op.fields.first { it.name == "name" }.carried)
    }
}
