package space.thefive.hr.mobile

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
        assertNull(Lane6AdminRow.parse(org.json.JSONObject("""{"id":"t3","title":"x","detail":"   "}""")).detail)
    }

    @Test fun aFieldRowCarriesTheSlugAndAContentRowDoesNot() {
        val area = Lane6AdminArea.parse("""{"orgId":"$org","title":"Company","rows":[""" +
            """{"id":"c1","title":"Legal name","key":"legal_name","value":"Villa Ltd"},""" +
            """{"id":"c2","title":"Bassam","subtitle":"HR"}]}""", org)
        assertEquals("legal_name", area.rows[0].fieldKey)
        assertNull(area.rows[1].fieldKey)
        assertEquals("tax_id",
            Lane6AdminRow.parse(org.json.JSONObject("""{"id":"c3","title":"Tax ID","fieldKey":"tax_id"}""")).fieldKey)
    }

    @Test fun theCompanyFormIsBuiltFromThePageAndSentWhole() {
        val rows = Lane6AdminArea.parse("""{"orgId":"$org","title":"Company","rows":[{"id":"name","title":"t","key":"name","value":"Villa"},{"id":"legal_name","title":"t","key":"legal_name","value":"Villa Ltd"},{"id":"tax_id","title":"t","key":"tax_id","value":"123"},{"id":"address","title":"t","key":"address","value":"1 Street"},{"id":"phone","title":"t","key":"phone","value":"+201000000000"},{"id":"email","title":"t","key":"email","value":"a@b.co"},{"id":"financial_year_start","title":"t","key":"financial_year_start","value":"2026-01-01"},{"id":"reg_no","title":"t","key":"reg_no","value":"R-9"},{"id":"legal_name_ar","title":"t","key":"legal_name_ar","value":"فيلا"},{"id":"address_en","title":"t","key":"address_en","value":"1 Street"},{"id":"address_ar","title":"t","key":"address_ar","value":"١ شارع"},{"id":"currency","title":"t","key":"currency","value":"EGP"}]}""", org).rows
        val form = Lane6CompanyForm.from(rows)
        assertNotNull(form)
        assertEquals("Villa Ltd", form!!.legalName)
        // The read names two of them differently from the write.
        assertEquals("R-9", form.registrationNumber)
        assertEquals("EGP", form.expectedCurrency)
        val changed = form.with("legal_name", "Villa Two")
        assertEquals("Villa Two", changed.legalName)
        assertEquals("Villa", changed.name)
        val json = changed.toJson()
        assertEquals(12, json.length())
        assertEquals("Villa Two", json.getString("legalName"))
        assertEquals("2026-01-01", json.getString("financialYearStart"))
    }

    @Test fun aPageThatDidNotSendEveryFieldRefusesToBuildTheForm() {
        val rows = Lane6AdminArea.parse("""{"orgId":"$org","title":"Company","rows":[""" +
            """{"id":"name","title":"Name","key":"name","value":"Villa"}]}""", org).rows
        assertNull(Lane6CompanyForm.from(rows))
        assertTrue(Lane6CompanyForm.missing(rows).contains("financial_year_start"))
        assertFalse(Lane6CompanyForm.missing(rows).contains("name"))
    }
}
