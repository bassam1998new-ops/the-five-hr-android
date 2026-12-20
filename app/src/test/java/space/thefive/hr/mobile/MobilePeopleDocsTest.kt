package space.thefive.hr.mobile

import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import space.thefive.hr.R

/**
 * The People and Documents rules, proved without a server: what the screens accept, what they refuse,
 * and exactly what travels to the server when they save.
 */
class MobilePeopleDocsTest {
    private val today = LocalDate.parse("2026-12-20")
    private val org = "11111111-2222-3333-4444-555555555555"
    private val personId = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"

    private fun record(overrides: Map<String, Any?> = emptyMap()): String {
        val row = linkedMapOf<String, Any?>(
            "id" to personId, "name" to "Mona Adel", "position" to "Accountant",
            "department" to "Finance", "branch" to "Cairo", "status" to "active",
            "email" to "mona@thefive.space", "phone" to "+201034901149",
            "nationalId" to "29809180101234", "code" to "EMP-001",
            "managerId" to null, "managerName" to null,
            "startDate" to "2025-03-01", "endDate" to null,
            "paymentMethod" to "bank", "account" to "****4471",
            "canEdit" to true, "canEndEmployment" to true,
        )
        overrides.forEach { (key, value) -> row[key] = value }
        val item = JSONObject()
        row.forEach { (key, value) -> item.put(key, value ?: JSONObject.NULL) }
        return JSONObject().put("orgId", org).put("item", item).toString()
    }

    @Test fun readsAPersonsRecord() {
        val person = PersonRecord.parse(record(), org, personId)
        assertEquals("Mona Adel", person.name)
        assertEquals("Finance", person.department)
        assertEquals(LocalDate.parse("2025-03-01"), person.startDate)
        assertNull(person.endDate)
        assertTrue(person.canEdit)
        assertTrue(person.canEndEmployment)
    }

    @Test fun aRecordFromAnotherWorkspaceOrWithAnExtraFieldIsRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            PersonRecord.parse(record(), "99999999-2222-3333-4444-555555555555", personId)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PersonRecord.parse(record(mapOf("salary" to 9000)), org, personId)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PersonRecord.parse(record(mapOf("status" to "archived")), org, personId)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PersonRecord.parse(record(), org, "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeef")
        }
    }

    @Test fun aValidEditHasNothingWrongWithIt() {
        val edit = PersonEdit.of(PersonRecord.parse(record(), org, personId))
        assertTrue(edit.errors(today).isEmpty)
        val json = JSONObject(edit.toJson())
        assertEquals("Mona Adel", json.getString("name"))
        assertEquals("29809180101234", json.getString("nationalId"))
        assertEquals("2025-03-01", json.getString("startDate"))
        assertTrue(json.isNull("managerId"))
        assertTrue(json.isNull("birthDate"))
    }

    @Test fun theEditRulesMatchTheWebs() {
        val base = PersonEdit.of(PersonRecord.parse(record(), org, personId))
        assertEquals(R.string.mobile_people_error_name, base.copy(name = "  ").errors(today).name)
        assertEquals(R.string.mobile_people_error_name_long,
            base.copy(name = "x".repeat(PERSON_NAME_MAX + 1)).errors(today).name)
        assertEquals(R.string.mobile_people_error_email, base.copy(email = "mona@").errors(today).email)
        assertEquals(R.string.mobile_people_error_email_long,
            base.copy(email = "a".repeat(PERSON_EMAIL_MAX) + "@x.io").errors(today).email)
        assertEquals(0, base.copy(email = "").errors(today).email)
        assertEquals(R.string.mobile_people_error_national_id_digits,
            base.copy(nationalId = "2980918010123a").errors(today).nationalId)
        assertEquals(R.string.mobile_people_error_national_id_length,
            base.copy(nationalId = "2980918010123").errors(today).nationalId)
        assertEquals(R.string.mobile_people_error_code_chars, base.copy(code = "EMP 001").errors(today).code)
        assertEquals(R.string.mobile_people_error_code_long,
            base.copy(code = "E".repeat(PERSON_CODE_MAX + 1)).errors(today).code)
        assertEquals(R.string.mobile_people_error_birth_date,
            base.copy(birthDate = today.plusDays(1)).errors(today).birthDate)
        assertEquals(R.string.mobile_people_error_start_date,
            base.copy(startDate = today.plusYears(2)).errors(today).startDate)
        assertEquals(R.string.mobile_people_error_payment_method,
            base.copy(paymentMethod = "cheque").errors(today).paymentMethod)
        assertEquals(R.string.mobile_people_error_account_long,
            base.copy(account = "1".repeat(PERSON_ACCOUNT_MAX + 1)).errors(today).account)
    }

    @Test fun thePhoneRuleFollowsEgyptWithoutInventingOthers() {
        assertEquals(0, PersonEdit.phoneProblem("+201034901149"))
        assertEquals(0, PersonEdit.phoneProblem("01034901149"))
        assertEquals(0, PersonEdit.phoneProblem("+20 2 2345 6789"))
        assertEquals(R.string.mobile_people_error_phone_egypt, PersonEdit.phoneProblem("0103490114"))
        assertEquals(R.string.mobile_people_error_phone_egypt, PersonEdit.phoneProblem("+201934901149"))
        assertEquals(R.string.mobile_people_error_phone_chars, PersonEdit.phoneProblem("0103abc"))
        assertEquals(R.string.mobile_people_error_phone, PersonEdit.phoneProblem("12345"))
        assertEquals(0, PersonEdit.phoneProblem(""))
    }

    @Test fun clearingAFieldTravelsAsNull() {
        val edit = PersonEdit.of(PersonRecord.parse(record(), org, personId)).copy(
            phone = "  ", email = "", managerId = "not-an-id", paymentMethod = "")
        val json = JSONObject(edit.toJson())
        assertTrue(json.isNull("phone"))
        assertTrue(json.isNull("email"))
        assertTrue(json.isNull("managerId"))
        assertTrue(json.isNull("paymentMethod"))
        assertEquals("Mona Adel", json.getString("name"))
    }

    @Test fun endingEmploymentNeedsADayAReasonAndWordsForOther() {
        val end = EmploymentEnd(today, "resignation", "")
        assertTrue(end.errors(LocalDate.parse("2025-03-01"), today).isEmpty)
        assertEquals(R.string.mobile_people_end_error_reason,
            end.copy(reason = "retired").errors(null, today).reason)
        assertEquals(R.string.mobile_people_end_error_note_required,
            end.copy(reason = "other", note = " ").errors(null, today).note)
        assertEquals(R.string.mobile_people_end_error_before_start,
            end.copy(lastWorkingDay = LocalDate.parse("2025-01-01")).errors(LocalDate.parse("2025-03-01"), today).lastWorkingDay)
        assertEquals(R.string.mobile_people_end_error_future,
            end.copy(lastWorkingDay = today.plusYears(3)).errors(null, today).lastWorkingDay)
        val json = JSONObject(EmploymentEnd(today, "other", "  moved abroad ").toJson())
        assertEquals("2026-12-20", json.getString("lastWorkingDay"))
        assertEquals("other", json.getString("reason"))
        assertEquals("moved abroad", json.getString("note"))
        assertTrue(JSONObject(EmploymentEnd(today, "resignation", "").toJson()).isNull("note"))
    }

    @Test fun aRequestNeedsAPersonATypeAndADueDateNotInThePast() {
        val draft = DocumentRequestDraft(personId, "passport", "", today.plusDays(7))
        assertEquals(0, draft.error(today))
        assertEquals(R.string.mobile_documents_request_error_person,
            draft.copy(employeeId = "mona").error(today))
        assertEquals(R.string.mobile_documents_request_error_type, draft.copy(docType = "photo").error(today))
        assertEquals(R.string.mobile_documents_request_error_due,
            draft.copy(dueAt = today.minusDays(1)).error(today))
        assertEquals(R.string.mobile_documents_request_error_note_long,
            draft.copy(note = "x".repeat(DOCUMENT_NOTE_MAX + 1)).error(today))
        val json = JSONObject(draft.toJson())
        assertEquals(personId, json.getString("employeeId"))
        assertEquals("passport", json.getString("docType"))
        assertEquals(today.plusDays(7).toString(), json.getString("dueAt"))
        assertTrue(json.isNull("note"))
    }

    @Test fun readsAPersonsDocuments() {
        val body = JSONObject().put("orgId", org).put("items", JSONArray().put(JSONObject()
            .put("id", personId).put("name", "Passport.pdf").put("docType", "passport")
            .put("expiresAt", "2027-01-31").put("status", "valid").put("daysUntil", 42)
            .put("createdAt", "2026-11-02T09:00:00Z"))).toString()
        val items = PersonDocument.parse(body, org)
        assertEquals(1, items.size)
        assertEquals(LocalDate.parse("2027-01-31"), items[0].expiresAt)
        assertEquals(LocalDate.parse("2026-11-02"), items[0].createdAt)
        assertThrows(IllegalArgumentException::class.java) {
            PersonDocument.parse(JSONObject().put("orgId", org).put("items", JSONArray().put(JSONObject()
                .put("id", personId).put("name", "x").put("docType", "passport").put("expiresAt", null)
                .put("status", "lost").put("daysUntil", null).put("createdAt", null))).toString(), org)
        }
    }

    @Test fun readsWhatPayrollAndAttendanceSay() {
        val payroll = PersonPayroll.parse(JSONObject().put("orgId", org).put("canSeeMoney", false)
            .put("items", JSONArray().put(JSONObject().put("company", "The Five HR")
                .put("baseSalary", null).put("latestNet", null).put("currency", "EGP"))).toString(), org)
        assertFalse(payroll.canSeeMoney)
        assertEquals("The Five HR", payroll.rows[0].company)

        val attendance = PersonAttendance.parse(JSONObject().put("orgId", org).put("month", "2026-12")
            .put("present", 18).put("late", 1).put("absent", 1)
            .put("days", JSONArray().put(JSONObject().put("date", "2026-12-01").put("state", "present")))
            .toString(), org, "2026-12")
        assertEquals(18, attendance.present)
        assertEquals(LocalDate.parse("2026-12-01"), attendance.days[0].date)
        assertThrows(IllegalArgumentException::class.java) {
            PersonAttendance.parse(JSONObject().put("orgId", org).put("month", "2026-12")
                .put("present", 0).put("late", 0).put("absent", 0)
                .put("days", JSONArray().put(JSONObject().put("date", "2026-12-01").put("state", "sleeping")))
                .toString(), org, "2026-12")
        }
        assertThrows(IllegalArgumentException::class.java) {
            PersonAttendance.parse(JSONObject().put("orgId", org).put("month", "2026-12")
                .put("present", 0).put("late", 0).put("absent", 0)
                .put("days", JSONArray()).toString(), org, "2026-11")
        }
    }

    @Test fun readsLeaveAndTheRequestsBothSidesSee() {
        val leave = PersonLeaveRow.parse(JSONObject().put("orgId", org)
            .put("items", JSONArray().put(JSONObject().put("id", personId).put("type", "Annual")
                .put("startDate", "2026-12-24").put("endDate", "2026-12-28").put("days", 5)
                .put("status", "approved"))).toString(), org)
        assertEquals(5, leave[0].days)
        assertEquals("approved", leave[0].status)

        val requests = DocumentRequests.parse(JSONObject().put("orgId", org).put("canRequest", true)
            .put("items", JSONArray().put(JSONObject().put("id", personId)
                .put("employeeId", personId).put("employeeName", "Mona Adel").put("docType", "national_id")
                .put("note", "Renewal").put("dueAt", "2027-01-15").put("status", "open")
                .put("requestedAt", "2026-12-18T10:00:00Z"))).toString(), org)
        assertTrue(requests.canRequest)
        assertEquals(1, requests.items.size)
        assertEquals(LocalDate.parse("2027-01-15"), requests.items[0].dueAt)
    }

    @Test fun theWorkspacesOwnWordsAreOfferedAsChoices() {
        val options = PersonFieldOptions.parse(JSONObject().put("departments", JSONArray().put("Finance"))
            .put("branches", JSONArray().put("Cairo")).toString())
        assertEquals(listOf("Finance"), options.departments)
        assertEquals(listOf("Cairo"), options.branches)
        assertThrows(IllegalArgumentException::class.java) {
            PersonFieldOptions.parse(JSONObject().put("departments", JSONArray().put(" "))
                .put("branches", JSONArray()).toString())
        }
    }

    @Test fun aFileMustHaveBytesAndANameBeforeItIsSent() {
        assertTrue(DocumentFile("id.pdf", "application/pdf", ByteArray(10)).isSendable())
        assertFalse(DocumentFile("", "application/pdf", ByteArray(10)).isSendable())
        assertFalse(DocumentFile("id.pdf", "application/pdf", ByteArray(0)).isSendable())
    }
}
