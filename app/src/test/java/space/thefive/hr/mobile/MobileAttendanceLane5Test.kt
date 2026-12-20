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

    @Test fun setupCarriesCheckpointsSpotAndPrintedCode() {
        val body = """{"orgId":"$org","places":[{"id":"p-1","name":"Maadi","active":true,
            "checkpoints":[{"id":"k-1","name":"Front door","lat":30.1,"lng":31.2,"radiusM":120}],
            "spot":{"photos":3,"ready":true},"printedQr":{"code":"ABCD","active":true}}]}"""
        val setup = AttendanceSetup.parse(body, org)
        val place = setup.places.first()
        assertEquals("Maadi", place.name)
        assertEquals(120, place.checkpoints.first().radiusM)
        assertTrue(place.spotReady)
        assertEquals(3, place.spotPhotos)
        assertEquals("ABCD", place.printedCode)
        assertTrue(place.printedActive)
    }

    @Test fun shiftsAndWorkingDaysRefuseWhatTheyCannotDraw() {
        val shifts = """{"orgId":"$org","shifts":[{"id":"s-1","name":"Morning","start":"09:00","end":"17:00",
            "days":["sun","mon"],"assigned":4}]}"""
        assertEquals(4, AttendanceShifts.parse(shifts, org).shifts.first().assigned)
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceShifts.parse(shifts.replace("\"sun\"", "\"funday\""), org)
        }
        val week = """{"orgId":"$org","week":{"sun":false,"mon":true,"tue":true,"wed":true,"thu":true,
            "fri":false,"sat":false},"exceptions":[{"date":"2026-12-24","working":false,"note":"Holiday"}]}"""
        val days = AttendanceWorkingDays.parse(week, org)
        assertFalse(days.week.getValue("fri"))
        assertTrue(days.week.getValue("mon"))
        assertEquals("Holiday", days.exceptions.first().note)
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceWorkingDays.parse(week.replace("\"sat\":false", "\"saturn\":false"), org)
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
        assertThrows(IllegalArgumentException::class.java) { decisionRequestBody("reject", "  ") }
        assertTrue(decisionRequestBody("approve", "").contains("\"decision\":\"approve\""))
        assertThrows(IllegalArgumentException::class.java) { decisionRequestBody("maybe", "no") }
    }

    @Test fun aMissingPersonIsNullRatherThanEmpty() {
        val body = """{"orgId":"$org","date":"2026-12-18","numbers":{"present":0,"late":0,"missing":0,
            "pending":0,"onLeave":0},"needsYou":[],"people":[]}"""
        val day = AttendanceDayBundle.parse(body, org, "2026-12-18")
        assertNull(day.person)
        assertEquals(0, day.people.size)
    }
}
