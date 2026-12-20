package space.thefive.hr.mobile

import java.time.LocalDateTime
import java.time.ZoneOffset
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import space.thefive.hr.R

/** The hiring rules, without a screen: what the server's body means, which rows a search keeps, how
 * a band reads, and when two slots clash. A shape the server changes fails here first. */
class MobileHiringModelsTest {
    private val board = """
        {"allowed":true,"reason":null,
         "stages":[{"key":"new","label":"New"},{"key":"screen","label":"Screening"},{"key":"offer","label":"Offer"}],
         "candidates":[
           {"id":"c1","applicationId":"a1","applicationVersion":"2026-12-19T09:00:00Z","name":"Nour Adel",
            "title":"Designer","stageKey":"new","stageLabel":"New","roleId":"r1","roleTitle":"Product designer",
            "source":"careers","daysInStage":4,"match":88,"warm":true},
           {"id":"c2","applicationId":"a2","name":"Hassan Kamal","title":"Engineer","stageKey":"screen",
            "stageLabel":"Screening","roleId":"r2","roleTitle":"Backend engineer","source":"LinkedIn",
            "daysInStage":2},
           {"id":"c3","applicationId":null,"name":"Tarek Sami","title":"Designer","stageKey":null,
            "stageLabel":"","roleTitle":"","source":"import","daysInStage":null}]}
    """.trimIndent()

    @Test fun boardKeepsEveryFieldAndTheTalentPool() {
        val parsed = HiringBoard.parse(board)
        assertTrue(parsed.allowed)
        assertEquals(listOf("new", "screen", "offer"), parsed.stages.map { it.key })
        assertEquals(3, parsed.candidates.size)
        val nour = parsed.candidates[0]
        assertEquals("a1", nour.applicationId)
        assertEquals("2026-12-19T09:00:00Z", nour.version)
        assertEquals(88, nour.match ?: -1)
        assertTrue(nour.warm)
        assertFalse(nour.inPool)
        val tarek = parsed.candidates[2]
        assertNull(tarek.stageKey)
        assertNull(tarek.applicationId)
        assertTrue(tarek.inPool)
        // A JSON null never becomes the four letters "null".
        assertNull(tarek.daysInStage)
        assertNotEquals("null", tarek.stageKey)
    }

    @Test fun aRefusedBoardIsNotAnEmptyOne() {
        val refused = HiringBoard.parse("""{"allowed":false,"reason":"no_profile","stages":[],"candidates":[]}""")
        assertFalse(refused.allowed)
        assertEquals("no_profile", refused.reason)
        assertTrue(refused.candidates.isEmpty())
    }

    @Test fun moveTargetsAreEveryOtherStage() {
        val stages = listOf(HiringStage("new", "New"), HiringStage("screen", "Screening"), HiringStage("offer", "Offer"))
        assertEquals(listOf("screen", "offer"), moveTargets(stages, "new").map { it.key })
        assertEquals(listOf("new", "screen", "offer"), moveTargets(stages, null).map { it.key })
    }

    @Test fun filtersNarrowByEveryFieldTheListShows() {
        val rows = HiringBoard.parse(board).candidates
        assertEquals(listOf("Nour Adel"), filterCandidates(rows, HiringFilters(query = "nour")).map { it.name })
        assertEquals(listOf("Hassan Kamal"), filterCandidates(rows, HiringFilters(stageKey = "screen")).map { it.name })
        assertEquals(listOf("Hassan Kamal"), filterCandidates(rows, HiringFilters(roleId = "r2")).map { it.name })
        assertEquals(listOf("Tarek Sami"), filterCandidates(rows, HiringFilters(source = "import")).map { it.name })
        assertEquals(listOf("Tarek Sami"), filterCandidates(rows, HiringFilters(poolOnly = true)).map { it.name })
        // A search reads the role too, not only the name.
        assertEquals(listOf("Nour Adel"), filterCandidates(rows, HiringFilters(query = "product")).map { it.name })
        assertEquals(rows, filterCandidates(rows, HiringFilters()))
        assertTrue(HiringFilters().isNarrowed.not())
        assertTrue(HiringFilters(query = "x").isNarrowed)
    }

    @Test fun sourcesAndRolesComeFromTheRowsThatExist() {
        val rows = HiringBoard.parse(board).candidates
        assertEquals(listOf("careers", "import", "LinkedIn"), hiringSources(rows))
        assertEquals(listOf("r2" to "Backend engineer", "r1" to "Product designer"), hiringRoleOptions(rows))
    }

    @Test fun aBandReadsTheWayTheWebCardDoes() {
        assertEquals("36k–50k EGP", roleSalaryBand(36_000, 50_000, "EGP"))
        assertEquals("20k+ EGP", roleSalaryBand(20_000, null, "EGP"))
        assertEquals("≤34k EGP", roleSalaryBand(null, 34_000, "EGP"))
        assertEquals("36–50 ألف EGP", roleSalaryBand(36_000, 50_000, "EGP", arabic = true))
        assertEquals("900+ EGP", roleSalaryBand(900, null, "EGP"))
        assertNull(roleSalaryBand(null, null, "EGP"))
    }

    @Test fun aBandIsValidOnlyWhenItsFloorIsUnderItsCeiling() {
        assertTrue(salaryRangeValid(null, null))
        assertTrue(salaryRangeValid(20_000, null))
        assertTrue(salaryRangeValid(20_000, 20_000))
        assertFalse(salaryRangeValid(30_000, 20_000))
    }

    @Test fun theFiveEgyptBandsAreThePrototypes() {
        assertEquals(5, EGYPT_ROLE_BLUEPRINTS.size)
        val people = EGYPT_ROLE_BLUEPRINTS.first { it.id == "people" }
        assertEquals("Sheikh Zayed", people.city)
        assertEquals(20_000, people.salaryMin)
        assertEquals(30_000, people.salaryMax)
        EGYPT_ROLE_BLUEPRINTS.forEach {
            assertTrue(it.salaryMin in 1..it.salaryMax)
            assertTrue(it.titleEn.isNotBlank() && it.titleAr.isNotBlank())
            assertTrue(ROLE_SENIORITY.contains(it.seniority))
        }
    }

    @Test fun rolesParseTheirFunnelAndAskForALookWhenTheWebWould() {
        val body = """
            {"allowed":true,"canManage":true,"roles":[
              {"id":"r1","title":"Product designer","state":"published","city":"New Cairo","department":"Design",
               "salaryMin":34000,"salaryMax":48000,"vacancies":2,"applicationCount":6,
               "funnel":{"total":6,"offer":1,"filled":0},"deadline":"2027-01-15","questionCount":4,
               "updatedAt":"2026-12-18T10:00:00Z","canManage":true},
              {"id":"r2","title":"Backend engineer","state":"draft","vacancies":1,"applicationCount":0},
              {"id":"r3","title":"Data analyst","state":"published","vacancies":1,"applicationCount":0},
              {"id":"r4","title":"Old role","state":"closed","vacancies":1,"applicationCount":9,
               "funnel":{"total":9,"offer":0,"filled":1}}]}
        """.trimIndent()
        val list = HiringRoleList.parse(body)
        assertTrue(list.allowed && list.canManage)
        assertEquals(4, list.roles.size)
        val designer = list.roles[0]
        assertEquals(1, designer.inOffer)
        assertEquals(2, designer.seatsLeft)
        assertEquals(4, designer.questionCount ?: -1)
        assertFalse(designer.needsAttention)
        assertTrue(list.roles[1].needsAttention)   // draft
        assertTrue(list.roles[2].needsAttention)   // live, nobody applied
        assertFalse(list.roles[3].needsAttention)  // closed and filled
        val kpis = roleKpis(list.roles)
        assertEquals(2, kpis.open)
        assertEquals(3, kpis.seatsLeft)            // 2 + 1 on the two live roles
        assertEquals(6, kpis.applicants)           // every role that is not closed or archived
        assertEquals(2, kpis.attention)
    }

    @Test fun linksReadTheirEffectiveStateAndAddress() {
        val body = """
            {"allowed":true,"orgName":"The Five HR","links":[
              {"id":"l1","roleId":"r1","roleTitle":"Product designer","label":"New Cairo · walk-in",
               "channel":"Walk-in","campaignState":"active","effective":"active",
               "publicPath":"/careers/acme/product-designer","totalApplications":12,"isDefault":false},
              {"id":"l2","roleId":"r1","roleTitle":"Product designer","label":"Careers hub",
               "channel":"Careers page","campaignState":"active","effective":"expired",
               "publicPath":"","totalApplications":0,"isDefault":true}]}
        """.trimIndent()
        val list = HiringLinkList.parse(body)
        assertEquals("The Five HR", list.orgName)
        assertTrue(list.links[0].live)
        assertFalse(list.links[1].live)   // expired, and no address to share
        assertEquals("https://thefive.space/careers/acme/product-designer",
            hiringLinkUrl(list.links[0].publicPath))
        assertEquals("", hiringLinkUrl(list.links[1].publicPath))
        assertEquals("https://thefive.space/x", hiringLinkUrl("/x"))
        assertEquals("https://elsewhere.example/y", hiringLinkUrl("https://elsewhere.example/y"))
    }

    private fun interview(id: String, name: String, at: String, minutes: Int, panel: List<String>,
        status: String = "scheduled") = HiringInterview(id, "a-$id", name, "Product designer", "hr",
        at, minutes, panel, status, null)

    @Test fun aClashIsTheSamePersonOrASharedPanelistInOverlappingMinutes() {
        val rows = listOf(
            interview("i1", "Nour Adel", "2026-12-21T09:00:00Z", 30, listOf("Omar Farouk")),
            interview("i2", "Hassan Kamal", "2026-12-21T09:15:00Z", 30, listOf("Mona Adel")),
            interview("i3", "Mariam Fouad", "2026-12-21T10:00:00Z", 30, listOf("Omar Farouk")),
            interview("i4", "Nour Adel", "2026-12-21T09:10:00Z", 30, listOf("Someone Else")),
            interview("i5", "Nour Adel", "2026-12-21T09:10:00Z", 30, listOf("Omar Farouk"), status = "cancelled"),
        )
        val slot = LocalDateTime.of(2026, 12, 21, 9, 0)
        val zone = ZoneOffset.UTC
        // 09:00 for 30 minutes against the same panelist at 09:15.
        val first = interviewConflicts(rows, "New person", listOf("Omar Farouk"), slot, 30, zone)
        assertEquals(listOf("i1"), first.map { it.id })
        // The same candidate twice, whoever the panel is.
        val sameCandidate = interviewConflicts(rows, "Nour Adel", emptyList(), slot, 30, zone)
        assertEquals(listOf("i1", "i4"), sameCandidate.map { it.id })
        // A cancelled interview is not a clash.
        assertTrue(interviewConflicts(rows.filter { it.id == "i5" }, "Nour Adel", listOf("Omar Farouk"),
            slot, 30, zone).isEmpty())
        // 10:00 does not overlap 09:00 for 30 minutes.
        assertTrue(interviewConflicts(rows.filter { it.id == "i3" }, "New person", listOf("Omar Farouk"),
            slot, 30, zone).isEmpty())
    }

    @Test fun interviewsSortByTheirOwnInstant() {
        val body = """
            {"allowed":true,"items":[
              {"id":"i1","candidateName":"Nour Adel","roleTitle":"Product designer","kind":"HR screen",
               "startsAt":"2026-12-21T09:00:00Z","minutes":45,"panelists":["Omar Farouk","Mona Adel"],
               "status":"scheduled","location":"Google Meet"}]}
        """.trimIndent()
        val list = HiringInterviewList.parse(body)
        assertEquals(1, list.items.size)
        assertEquals(45, list.items[0].minutes)
        assertEquals(listOf("Omar Farouk", "Mona Adel"), list.items[0].panelists)
        assertNotNull(parseHiringInstant("2026-12-21T09:00:00Z"))
        assertNull(parseHiringInstant("tomorrow"))
        assertEquals("HR screen", interviewKindLabel("hr screen"))
        assertEquals("Technical", interviewKindLabel("technical"))
    }

    @Test fun theArchiveHoldsBothKindsOfRow() {
        val body = """
            {"allowed":true,
             "candidates":[{"id":"c1","name":"Tarek Sami","roleTitle":"Designer","archivedAt":"2026-12-01T09:00:00Z"}],
             "roles":[{"id":"r9","title":"Old role","archivedAt":"2026-11-20T09:00:00Z"}]}
        """.trimIndent()
        val archive = HiringArchive.parse(body)
        assertTrue(archive.allowed)
        assertEquals("Designer", archive.candidates[0].roleTitle)
        assertEquals("Old role", archive.roles[0].title)
    }

    @Test fun dinaInterviewsCarryTheirStateAndScore() {
        val body = """
            {"allowed":true,"items":[
              {"id":"d1","candidateName":"Nour Adel","roleTitle":"Product designer","state":"completed",
               "score":82,"at":"2026-12-19T09:00:00Z"},
              {"id":"d2","candidateName":"Hassan Kamal","state":"live","score":null}]}
        """.trimIndent()
        val list = DinaInterviewList.parse(body)
        assertEquals(2, list.items.size)
        assertEquals(82, list.items[0].score ?: -1)
        assertNull(list.items[1].score)
        assertEquals(R.string.mobile_hiring_dina_state_live, dinaStateLabel("live"))
        assertEquals(R.string.mobile_hiring_dina_state_invited, dinaStateLabel("anything else"))
    }

    @Test fun aCvReadsBackAsTheDraftItIs() {
        val body = """
            {"ok":true,"candidate":{"id":"c9","name":"Nour Adel","email":"nour@example.invalid",
             "phone":"+201000000000","title":"Product designer","city":"Cairo","skills":["Figma","RTL UX"],"years":6}}
        """.trimIndent()
        val draft = CvDraft.parse(body)
        assertEquals("Nour Adel", draft.name)
        assertEquals("nour@example.invalid", draft.email)
        assertEquals(listOf("Figma", "RTL UX"), draft.skills)
        assertEquals(6, draft.years ?: -1)
        // A body with only a parsed block still reads.
        val bare = CvDraft.parse("""{"parsed":{"name":"Only A Name"}}""")
        assertEquals("Only A Name", bare.name)
        assertNull(bare.email)
        assertTrue(bare.skills.isEmpty())
    }

    @Test fun aPasteIsRefusedBeforeTheRequest() {
        assertEquals(R.string.mobile_hiring_import_empty, cvTextProblem("   "))
        assertEquals(R.string.mobile_hiring_import_long, cvTextProblem("x".repeat(CV_TEXT_MAX + 1)))
        assertEquals(0, cvTextProblem("Nour Adel, product designer"))
    }

    @Test fun salaryTypingKeepsDigitsOnlyAndRefusesWhatItCannotHold() {
        assertEquals(36_000, salaryText("36,000") ?: -1)
        assertNull(salaryText(""))
        assertNull(salaryText("abc"))
        assertNull(salaryText("123456789"))
        assertEquals(0, salaryText("0") ?: -1)
    }

    @Test fun aWriteBodyCarriesNullsAsJsonNulls() {
        val body = JSONObject(hiringJson("title" to "Designer", "salaryMin" to null, "vacancies" to 2,
            "panelists" to listOf("Omar", "Mona")))
        assertEquals("Designer", body.getString("title"))
        assertTrue(body.isNull("salaryMin"))
        assertEquals(2, body.getInt("vacancies"))
        assertEquals(2, body.getJSONArray("panelists").length())
    }
}
