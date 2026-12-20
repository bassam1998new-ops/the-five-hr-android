package space.thefive.hr.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileAttendanceLane5Test {
    private val org = "org-1"

    private fun dayBody(date: String = "2026-12-18", orgId: String = org, needsYou: String = "[]",
        people: String = """[{"employeeId":"e-2","name":"Nour","state":"present","firstIn":"09:00","lastOut":"17:00","minutes":480,"lateMin":0}]""",
        person: String = """{"employeeId":"e-1","name":"Bassam","state":"present","firstIn":"09:04",
            "lastOut":"17:30","minutes":506,"lateMin":0,"missingCheckout":false,"autoCloseNeedsReview":false,
            "manualCorrected":false,
            "punches":[{"id":"11111111-1111-1111-1111-111111111111","kind":"in","at":"09:04","place":"Maadi",
              "method":"face","evidence":{"photoUrl":"https://files.example/x.jpg","lat":30.1,"lng":31.2,
              "accuracyM":12.0,"capturedAt":"2026-12-18T09:04:11Z"}}],
            "corrections":[{"correctionId":"c-1","kind":"out","time":"17:30","date":"2026-12-18",
              "status":"pending","reason":"forgot to check out"}],
            "changes":[{"at":"2026-12-19T08:00:00Z","by":"HR","what":"Approved the checkout"}]}"""): String =
        """{"orgId":"$orgId","date":"$date","evaluatedForCairoDate":"2026-12-20",""" +
            """"numbers":{"present":2,"late":0,"missing":0,"pending":0,"onLeave":0},""" +
            """"needsYou":$needsYou,"people":$people,"person":$person}"""

    @Test fun readsADayWithItsEvidenceAndHistory() {
        val day = AttendanceDayBundle.parse(dayBody(), org, "2026-12-18")
        assertEquals("2026-12-18", day.date)
        assertEquals(2, day.numbers.present)
        assertEquals("2026-12-20", day.today)
        assertEquals(1, day.people.size)
        val person = requireNotNull(day.person)
        assertEquals("Bassam", person.name)
        assertEquals(506, person.minutes)
        assertEquals(1, person.punches.size)
        val punch = person.punches.first()
        assertEquals("in", punch.kind)
        assertEquals("09:04", punch.at)
        assertTrue(requireNotNull(punch.evidence).hasPhoto)
        assertEquals("geo:30.1,31.2?q=30.1,31.2", punch.evidence!!.mapUri)
        assertEquals(1, person.corrections.size)
        assertEquals("pending", person.corrections.first().status)
        assertEquals("2026-12-18", person.corrections.first().date)
        assertEquals(1, person.changes.size)
        assertEquals("HR", person.changes.first().by)
    }

    @Test fun refusesAnotherWorkspaceOrDay() {
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceDayBundle.parse(dayBody(orgId = "org-2"), org, "2026-12-18")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceDayBundle.parse(dayBody(), org, "2026-12-19")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceDayBundle.parse(dayBody(date = "18-12-2026"), org, "18-12-2026")
        }
    }

    @Test fun refusesAPunchWithoutATimeAndAnInsecurePhoto() {
        val noTime = dayBody(person = """{"employeeId":"e-1","name":"B","state":"present","punches":[
            {"id":"11111111-1111-1111-1111-111111111111","kind":"in"}]}""")
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceDayBundle.parse(noTime, org, "2026-12-18")
        }
        val insecure = dayBody(person = """{"employeeId":"e-1","name":"B","state":"present","punches":[
            {"id":"11111111-1111-1111-1111-111111111111","kind":"in","at":"09:04",
             "evidence":{"photoUrl":"http://files.example/x.jpg"}}]}""")
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceDayBundle.parse(insecure, org, "2026-12-18")
        }
    }

    @Test fun requestsSplitIntoOpenAndDecided() {
        val body = """{"orgId":"$org","requests":[
            {"correctionId":"c-1","kind":"in","time":"09:04","date":"2026-12-18","status":"pending","reason":"no signal"},
            {"correctionId":"c-2","kind":"out","time":"17:00","date":"2026-12-17","status":"more_info","question":"Which door?"},
            {"correctionId":"c-3","kind":"out","time":"17:10","date":"2026-12-16","status":"approved","decisionNote":"Ok"}]}"""
        val requests = MyAttendanceRequests.parse(body, org)
        assertEquals(2, requests.open.size)
        assertEquals(1, requests.decided.size)
        assertEquals("Which door?", requests.open.last().question)
        assertEquals("Ok", requests.decided.first().decisionNote)
    }

    @Test fun verifyQueueSplitsByWhoItWaitsOn() {
        val body = """{"orgId":"$org","requests":[
            {"correctionId":"c-1","employeeId":"e-1","employeeName":"Bassam","kind":"in","time":"09:04",
             "date":"2026-12-18","status":"pending","reason":"no signal"},
            {"correctionId":"c-2","employeeId":"e-2","employeeName":"Nour","kind":"out","time":"17:00",
             "date":"2026-12-18","status":"more_info","question":"Which door?"}]}"""
        val queue = AttendanceVerifyQueue.parse(body, org)
        assertEquals(1, queue.waitingOnWorkspace.size)
        assertEquals(1, queue.waitingOnEmployee.size)
    }

    /* A PLACE HAS ONE PIN, the way the web has it: no list, no name, no second point. */
    @Test fun setupCarriesOnePinPerPlaceSpotAndPrintedCode() {
        val body = """{"orgId":"$org","places":[{"id":"p-1","name":"Maadi","active":true,
            "pin":{"lat":30.1,"lng":31.2,"radiusM":120,"maxAccuracyM":80},
            "spot":{"photos":3,"ready":true},"printedQr":{"code":"ABCD","active":true}}]}"""
        val place = AttendanceSetup.parse(body, org).places.first()
        assertEquals("Maadi", place.name)
        assertEquals(120, place.pin?.radiusM)
        assertEquals(80, place.pin?.maxAccuracyM)
        assertTrue(place.spotReady)
        assertEquals(3, place.spotPhotos)
        assertEquals("ABCD", place.printedCode)
        assertTrue(place.printedActive)

        /* A place with no pin is a place with no pin, not a place with an empty list. */
        assertNull(AttendanceSetup.parse("""{"orgId":"$org","places":[{"id":"p-2","name":"Zamalek"}]}""",
            org).places.first().pin)

        /* The older single entry under `checkpoints` is still read as the same one pin. */
        val legacy = AttendanceSetup.parse("""{"orgId":"$org","places":[{"id":"p-3","name":"Maadi",
            "checkpoints":[{"id":"k-1","name":"Front door","lat":30.1,"lng":31.2,"radiusM":120}]}]}""", org)
        assertEquals(120, legacy.places.first().pin?.radiusM)

        assertThrows(IllegalArgumentException::class.java) {
            AttendanceSetup.parse("""{"orgId":"$org","places":[{"id":"p-4","name":"Maadi",
                "pin":{"lat":30.1,"lng":31.2,"radiusM":120,"maxAccuracyM":2000}}]}""", org)
        }
    }

    @Test fun shiftsAndWorkingDaysRefuseWhatTheyCannotDraw() {
        val shifts = """{"orgId":"$org","shifts":[{"id":"s-1","name":"Morning","start":"09:00","end":"17:00",
            "days":["sun","mon"],"assigned":4}]}"""
        assertEquals(4, AttendanceShifts.parse(shifts, org).shifts.first().assigned)
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceShifts.parse(shifts.replace("\"sun\"", "\"funday\""), org)
        }
        val week = """{"orgId":"$org","week":{"sun":"working","mon":"working","tue":"working","wed":"working",
            "thu":"working","fri":"off","sat":"inherits"},"preview":[
            {"date":"2026-12-24","state":"unknown","working":4,"onLeave":1},
            {"date":"2026-12-25","state":"off"}]}"""
        val days = AttendanceWorkingDays.parse(week, org)
        assertEquals("off", days.week.getValue("fri"))
        assertEquals("inherits", days.week.getValue("sat"))
        assertEquals("unknown", days.preview.first().state)
        assertEquals(1, days.preview.first().onLeave)
        assertNull(days.preview[1].working)
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceWorkingDays.parse(week.replace("\"sat\":\"inherits\"", "\"saturn\":\"off\""), org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceWorkingDays.parse(week.replace("\"state\":\"off\"", "\"state\":\"resting\""), org)
        }
    }

    @Test fun personMonthRefusesDaysOutsideTheMonth() {
        val body = """{"orgId":"$org","month":"2026-12","person":{"employeeId":"e-1","name":"Bassam"},
            "summary":{"present":2,"absent":0,"leave":1,"hours":"16h"},
            "days":[{"date":"2026-12-18","state":"present","firstIn":"09:04","lastOut":"17:30","minutes":506},
                    {"date":"2026-12-17","state":"absent"}]}"""
        val month = PersonMonth.parse(body, org, "2026-12")
        assertEquals(2, month.days.size)
        assertEquals("Bassam", month.person.name)
        assertThrows(IllegalArgumentException::class.java) {
            PersonMonth.parse(body.replace("2026-12-17", "2026-11-17"), org, "2026-12")
        }
    }

    @Test fun officeFloorKeepsPresenceHonest() {
        val grid = """{"visible":true,"canSetup":true,"spaces":[{"id":"s","name":"Maadi","enabled":true}],
            "rooms":[{"id":"r-1","name":"Studio","description":"Ideas happen here","kind":"meeting",
              "privacy":"open","capacity":6,"occupants":[{"name":"Nour"}]}]}"""
        val office = OfficeFloor.parse(grid, org)
        assertTrue(office.visible)
        assertFalse(office.hasLayout)
        assertEquals("Maadi", office.spaceName)
        assertEquals("Studio", office.rooms.first().name)
        assertFalse(office.presenceLive)
        assertTrue(office.roomPresence(office.rooms.first()).isEmpty())

        val live = """{"visible":true,"floor":{"width":800,"height":600,"rooms":[
            {"id":"r-1","name":"Studio","kind":"meeting","privacy":"open","capacity":6,
             "worldX":40,"worldY":20,"worldWidth":200,"worldHeight":140,"occupants":[{"name":"Nour"}]}]},
            "presence":{"live":true,"people":[{"employeeId":"e-2","name":"Nour","roomId":"r-1","available":true}]}}"""
        val placed = OfficeFloor.parse(live, org)
        assertTrue(placed.hasLayout)
        assertEquals(200, placed.rooms.first().width)
        assertTrue(placed.presenceLive)
        assertEquals(listOf("Nour"), placed.roomPresence(placed.rooms.first()))
    }

    @Test fun officeFloorRefusesAnotherWorkspace() {
        assertThrows(IllegalArgumentException::class.java) {
            OfficeFloor.parse("""{"orgId":"org-2","visible":true,"rooms":[]}""", org)
        }
    }

    @Test fun bodiesCarryOnlyWhatThePersonChose() {
        val ask = correctionRequestBody("in", "2026-12-18", "09:04", "  the gate was shut  ", null)
        assertTrue(ask.contains("\"reason\":\"the gate was shut\""))
        assertFalse(ask.contains("placeId"))
        assertThrows(IllegalArgumentException::class.java) {
            correctionRequestBody("in", "2026-12-18", "09:04", "   ", null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            correctionRequestBody("sideways", "2026-12-18", "09:04", "why", null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            correctionRequestBody("in", "18/12/2026", "09:04", "why", null)
        }
        assertThrows(IllegalArgumentException::class.java) { decisionRequestBody("reject", "  ", "", false) }
        assertThrows(IllegalArgumentException::class.java) { decisionRequestBody("maybe", "no", "", false) }
    }

    /* A WITNESS REQUEST'S APPROVAL CARRIES THE CODE. Without one it is the tap the web refuses to
     * count; a plain time correction has no code to give and keeps its one-tap approval. */
    @Test fun aWitnessApprovalCarriesTheCodeAndAPlainOneDoesNot() {
        val witnessed = decisionRequestBody("approve", "", "  abc123  ", true)
        assertTrue(witnessed.contains("\"decision\":\"approve\""))
        assertTrue(witnessed.contains("\"witnessCode\":\"abc123\""))
        assertThrows(IllegalArgumentException::class.java) { decisionRequestBody("approve", "", "   ", true) }

        val plain = decisionRequestBody("approve", "", "", false)
        assertTrue(plain.contains("\"decision\":\"approve\""))
        assertFalse(plain.contains("witnessCode"))

        val reject = decisionRequestBody("reject", "not mine", "", true)
        assertFalse(reject.contains("witnessCode"))
        val more = decisionRequestBody("more_info", "which gate?", "", true)
        assertFalse(more.contains("witnessCode"))
    }

    /* The queue's own flag is what decides: absent means a plain correction, never a witness. */
    @Test fun theQueueSaysWhichCorrectionsAreWitnessRequests() {
        val queue = AttendanceVerifyQueue.parse("""{"orgId":"$org","requests":[
            {"correctionId":"c1","kind":"in","time":"09:04","status":"pending","reason":"the gate was shut",
             "employeeId":"e-2","employeeName":"Nour"},
            {"correctionId":"c2","kind":"out","time":"17:10","status":"pending","reason":"ask HR",
             "employeeId":"e-3","employeeName":"Hala","witnessRequest":true}]}""", org)
        assertFalse(queue.requests.first { it.id == "c1" }.witnessRequest)
        assertTrue(queue.requests.first { it.id == "c2" }.witnessRequest)
    }

    /* The server's refusal word is what HR is told; a body that is not JSON is no word at all. */
    @Test fun aRefusalWordIsReadOnlyWhenTheServerSentOne() {
        assertEquals("expired", refusalWord("""{"code":"expired"}"""))
        assertNull(refusalWord("""{"code":""}"""))
        assertNull(refusalWord("<html>502</html>"))
        assertNull(refusalWord(""))
    }

    @Test fun aMissingPersonIsNullRatherThanEmpty() {
        val body = """{"orgId":"$org","date":"2026-12-18","numbers":{"present":0,"late":0,"missing":0,
            "pending":0,"onLeave":0},"needsYou":[],"people":[]}"""
        val day = AttendanceDayBundle.parse(body, org, "2026-12-18")
        assertNull(day.person)
        assertEquals(0, day.people.size)
    }
}

class MobileAttendanceWriteTest {
    private val org = "org-1"

    @Test fun aPlaceIsANameAndOnlyAnIdWhenItExists() {
        assertTrue(placeBody(null, "  Maadi  ").contains("\"name\":\"Maadi\""))
        assertFalse(placeBody(null, "Maadi").contains("\"id\""))
        assertTrue(placeBody("p-1", "Maadi").contains("\"id\":\"p-1\""))
        assertThrows(IllegalArgumentException::class.java) { placeBody(null, "   ") }
    }

    /* The pin body is the web's own setPlacePin: a point, a radius and an accuracy, in its bounds. */
    @Test fun aPinRefusesAPointOrRadiusOutsideTheWebsBounds() {
        val body = pinBody(30.1, 31.2, 120, 80)
        assertTrue(body.contains("\"radiusM\":120"))
        assertTrue(body.contains("\"maxAccuracyM\":80"))
        assertThrows(IllegalArgumentException::class.java) { pinBody(91.0, 31.2, 120, 80) }
        assertThrows(IllegalArgumentException::class.java) { pinBody(30.1, 181.0, 120, 80) }
        assertThrows(IllegalArgumentException::class.java) { pinBody(30.1, 31.2, 19, 80) }
        assertThrows(IllegalArgumentException::class.java) { pinBody(30.1, 31.2, 1001, 80) }
        assertThrows(IllegalArgumentException::class.java) { pinBody(30.1, 31.2, 120, 4) }
        assertThrows(IllegalArgumentException::class.java) { pinBody(30.1, 31.2, 120, 1001) }
    }

    /* A SPOT SETUP IS A DRAFT OF THREE PHOTOS, then a label, then the words HR confirmed. */
    @Test fun aSpotPhotoNamesItsSlotAndHasACeiling() {
        val body = spotPhotoBody("setup-1", 2, byteArrayOf(1, 2, 3))
        assertTrue(body.contains("\"photo\":\"AQID\""))
        assertTrue(body.contains("\"index\":2"))
        assertTrue(body.contains("\"setupId\":\"setup-1\""))
        assertThrows(IllegalArgumentException::class.java) { spotPhotoBody("setup-1", 4, byteArrayOf(1)) }
        assertThrows(IllegalArgumentException::class.java) { spotPhotoBody("setup-1", 1, ByteArray(0)) }
        assertThrows(IllegalArgumentException::class.java) {
            spotPhotoBody("setup-1", 1, ByteArray(1_600_001))
        }
        val draft = SpotDraft.parse("""{"orgId":"$org","setupId":"s-1",
            "savedPhotoUrls":["https://files.example/1.jpg",null]}""", org)
        assertEquals("s-1", draft.setupId)
        assertEquals(3, draft.photos.size)
        assertTrue(draft.photos[0] != null)
        assertNull(draft.photos[1])
        assertThrows(IllegalArgumentException::class.java) {
            SpotDraft.parse("""{"orgId":"other","setupId":"s-1"}""", org)
        }
    }

    /* THE ACTIVATION IS THE DRAFT AND ITS NAME, the way the web's own saveSpot sends it. No word
     * list: the phone has no words the server gave it, so it invents none. */
    @Test fun theSpotIsTurnedOnWithItsNameAndNothingElse() {
        val body = spotActivateBody("s-1", "  Reception desk  ")
        assertTrue(body.contains("\"label\":\"Reception desk\""))
        assertTrue(body.contains("\"setupId\":\"s-1\""))
        assertFalse(body.contains("confirmedWords"))
        assertThrows(IllegalArgumentException::class.java) { spotActivateBody("s-1", "   ") }
        assertEquals("spot-9", SpotActivated.parse("""{"orgId":"$org","spotId":"spot-9"}""", org).spotId)
    }

    /* The code and whether it is on. The printed sheet is the web's, so the phone carries no image
     * and has nothing to print. */
    @Test fun thePrintedCodeIsItsCodeAndItsSwitch() {
        val qr = PrintedQr.parse("""{"orgId":"$org","code":"ABCD","active":true}""", org)
        assertEquals("ABCD", qr.code)
        assertTrue(qr.active)
        assertFalse(PrintedQr.parse("""{"orgId":"$org","code":"ABCD","active":false}""", org).active)
        assertThrows(IllegalArgumentException::class.java) {
            PrintedQr.parse("""{"orgId":"other","code":"ABCD","active":true}""", org)
        }
    }

    @Test fun theWeekNeedsSevenAnswersAndThreeStates() {
        val week = attendanceWeekdays.associateWith { if (it == "fri" || it == "sat") "off" else "working" }
        assertTrue(weekBody(week).contains("\"fri\":\"off\""))
        assertThrows(IllegalArgumentException::class.java) { weekBody(mapOf("sun" to "working")) }
        assertThrows(IllegalArgumentException::class.java) { weekBody(week + ("sun" to "maybe")) }
        val saved = WeekSaved.parse("""{"orgId":"$org","week":{"sun":"inherits","mon":"working","tue":"working",
            "wed":"working","thu":"working","fri":"off","sat":"off"}}""", org)
        assertEquals("working", saved.week.getValue("mon"))
        assertEquals("inherits", saved.week.getValue("sun"))
        assertThrows(IllegalArgumentException::class.java) {
            WeekSaved.parse("""{"orgId":"$org","week":{"mon":"working"}}""", org)
        }
    }

    /* THE WEEK IS TWO STEPS: a preview that says what it would do, then an apply that carries that
     * preview's token and hash. Nothing here applies a week nobody previewed. */
    @Test fun theWeekPreviewSaysWhatItWouldDo() {
        val hash = "a".repeat(64)
        val body = """{"orgId":"$org","week":{"sun":"inherits","mon":"working","tue":"working",
            "wed":"working","thu":"working","fri":"off","sat":"off"},
            "summary":{"affectedCount":34,"lockedPayrollCount":2,"leaveOverlapCount":1},
            "canApply":true,"reason":null,"token":"1712345678.$hash","requestHash":"$hash",
            "expiresAt":"2026-12-20T21:00:00.000Z","people":[{"name":"Nour"},{"name":"Hala"}]}"""
        val preview = WeekPreview.parse(body, org)
        assertEquals(34, preview.affectedCount)
        assertEquals(2, preview.lockedPayrollCount)
        assertEquals(listOf("Nour", "Hala"), preview.people)
        assertTrue(preview.canApply)
        assertNull(preview.reason)

        /* A change with no effect cannot be applied, and the phone is told why rather than guessing. */
        val nothing = WeekPreview.parse(body.replace("\"canApply\":true,\"reason\":null",
            "\"canApply\":false,\"reason\":\"no_changes\""), org)
        assertFalse(nothing.canApply)
        assertEquals("no_changes", nothing.reason)

        /* A preview that says both things at once is not a preview the phone will draw. */
        assertThrows(IllegalArgumentException::class.java) {
            WeekPreview.parse(body.replace("\"reason\":null", "\"reason\":\"no_changes\""), org)
        }
        assertThrows(IllegalArgumentException::class.java) { WeekPreview.parse(body, "other-org") }
        assertThrows(IllegalArgumentException::class.java) {
            WeekPreview.parse(body.replace(hash, "not-a-hash"), org)
        }
    }

    /* GIVING A SHIFT IS REVIEWED TOO: the preview names the people, says whether it may be applied,
     * and hands back the token and hash the apply must carry. */
    @Test fun theShiftAssignmentIsPreviewedBeforeItIsApplied() {
        val hash = "d".repeat(64)
        val body = """{"orgId":"$org","shiftId":"sh-1","summary":{"targetCount":12,"affectedCount":7,
            "customCount":1,"unknownAfterCount":0,"missingHoursCount":0,"leaveOverlapCount":2,
            "lockedPayrollCount":1,"supersededFutureCount":9,"restorationReviewCount":0},
            "canApply":true,"reason":null,
            "token":"1712345678.$hash","requestHash":"$hash","expiresAt":"2026-12-20T21:00:00.000Z",
            "people":[{"employeeId":"e-1","name":"Nour","changed":true},
                      {"employeeId":"e-2","name":"Hala","changed":false}]}"""
        val preview = ShiftAssignPreview.parse(body, org, "sh-1")
        assertTrue(preview.canApply)
        assertEquals(12, preview.targetCount)
        assertEquals(7, preview.affectedCount)
        assertEquals(2, preview.leaveOverlapCount)
        assertEquals(1, preview.lockedPayrollCount)
        /* Future assignments are summed across people, so this one may exceed the target count. */
        assertEquals(9, preview.supersededFutureCount)
        assertEquals(listOf("Nour", "Hala"), preview.people.map { it.name })
        assertEquals(listOf(true, false), preview.people.map { it.changed })
        assertThrows(IllegalArgumentException::class.java) {
            ShiftAssignPreview.parse(body, org, "sh-2")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ShiftAssignPreview.parse(body.replace("\"canApply\":true,\"reason\":null",
                "\"canApply\":false,\"reason\":\"no_changes\"").replace("\"reason\":null", "\"reason\":\"x\""), org, "sh-1")
        }
    }

    /* The apply carries the previewed week and the three things that make it that write. */
    @Test fun theWeekApplyCarriesItsPreviewAndOperation() {
        val week = attendanceWeekdays.associateWith { if (it == "fri") "off" else "working" }
        val hash = "b".repeat(64)
        val body = weekApplyBody(week, "op-1", "1712345678.$hash", hash)
        assertTrue(body.contains("\"operationId\":\"op-1\""))
        assertTrue(body.contains("\"requestHash\":\"$hash\""))
        assertTrue(body.contains("\"token\":\"1712345678.$hash\""))
        assertTrue(body.contains("\"fri\":\"off\""))
        assertThrows(IllegalArgumentException::class.java) { weekApplyBody(week, " ", "t", hash) }
        assertThrows(IllegalArgumentException::class.java) { weekApplyBody(week, "op-1", " ", hash) }
        assertThrows(IllegalArgumentException::class.java) { weekApplyBody(week, "op-1", "t", "short") }
    }

    /* The apply refuses with `outcome` plus `reason`; only a word the RPCs use is read as one. */
    @Test fun aWeekRefusalIsReadFromItsReason() {
        assertEquals("preview_stale", refusalReason("""{"outcome":"unavailable","reason":"preview_stale"}"""))
        assertEquals("no_changes", refusalReason("""{"outcome":"unavailable","reason":"no_changes"}"""))
        assertNull(refusalReason("""{"outcome":"unavailable","reason":"something_else"}"""))
        assertNull(refusalReason("""{"ok":false}"""))
        assertNull(refusalReason(""))
    }

    @Test fun aShiftAssignmentCarriesEachPersonOnce() {
        val hash = "c".repeat(64)
        val body = shiftAssignBody(listOf("e-1", "e-2", "e-1"), "op-1", "1712345678.$hash", hash)
        assertEquals(2, Regex("\"e-").findAll(body).count())
        assertTrue(body.contains("\"operationId\":\"op-1\""))
        assertThrows(IllegalArgumentException::class.java) {
            shiftAssignBody(emptyList(), "op-1", "t", hash)
        }
        assertThrows(IllegalArgumentException::class.java) {
            shiftAssignBody(listOf("e-1"), " ", "t", hash)
        }
        assertThrows(IllegalArgumentException::class.java) { shiftAssignBody(listOf(" ")) }
        val people = ShiftPeople.parse("""{"orgId":"$org","shiftId":"s-1","people":[
            {"employeeId":"e-1","name":"Bassam","assigned":true},
            {"employeeId":"e-2","name":"Nour","assigned":false}]}""", org, "s-1")
        assertEquals(2, people.people.size)
        assertTrue(people.people.first().assigned)
        assertThrows(IllegalArgumentException::class.java) {
            ShiftPeople.parse("""{"orgId":"$org","shiftId":"s-2","people":[]}""", org, "s-1")
        }
        assertEquals(3, ShiftAssigned.parse("""{"orgId":"$org","assigned":3}""", org).assigned)
    }

    @Test fun aRoomKeepsItsPlaceAndItsPurpose() {
        val body = roomBody(null, "Studio", "Ideas happen here", "meeting", "open", 6, 40, 20, 200, 140)
        assertTrue(body.contains("\"worldWidth\":200"))
        assertTrue(body.contains("\"privacy\":\"open\""))
        assertThrows(IllegalArgumentException::class.java) {
            roomBody(null, "Studio", "", "kitchen", "open", 6, 40, 20, 200, 140)
        }
        assertThrows(IllegalArgumentException::class.java) {
            roomBody(null, "Studio", "", "meeting", "secret", 6, 40, 20, 200, 140)
        }
        assertThrows(IllegalArgumentException::class.java) {
            roomBody(null, "Studio", "", "meeting", "open", 6, 40, 20, 10, 140)
        }
        assertThrows(IllegalArgumentException::class.java) {
            roomBody(null, "Studio", "", "meeting", "open", 0, 40, 20, 200, 140)
        }
        val room = FloorRoom("r-1", "Studio", "Ideas happen here", "meeting", "open", 6, 40, 20, 200, 140,
            emptyList())
        val layout = layoutBody(800, 600, listOf(room))
        assertTrue(layout.contains("\"width\":800"))
        assertThrows(IllegalArgumentException::class.java) { layoutBody(800, 600, emptyList()) }
        assertEquals("r-9", RoomSaved.parse("""{"orgId":"$org","roomId":"r-9","version":3}""", org).roomId)
    }
}
