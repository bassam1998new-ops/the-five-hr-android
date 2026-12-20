package space.thefive.hr.mobile

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import org.json.JSONArray
import org.json.JSONObject

/* HIRING ON THE PHONE — what the server says, and the rules that read it.
 *
 * Everything here is pure: a body in, a typed row out, and the small decisions the screens make
 * (which stages a candidate may move to, whether a slot clashes, how a pay band reads). The screens
 * hold no parsing of their own, so a shape the server changes fails one unit test instead of
 * half a screen.
 *
 * The screens ask the server through [HiringGateway]. The routes behind it are listed on the
 * interface: today only the board read exists on staging, and every other call answers
 * [HIRING_ROUTE_MISSING] until its route lands.
 */

/** A string field, or null when the server sent null. Android's optString answers "null" for a
 * JSON null, which is a value no screen should ever compare against. */
internal fun text(row: JSONObject, name: String): String? =
    if (row.isNull(name)) null else row.optString(name).takeIf { it.isNotBlank() && it != "null" }

internal fun intOrNull(row: JSONObject, name: String): Int? =
    if (row.isNull(name)) null else row.optInt(name)

internal fun doubleOrNull(row: JSONObject, name: String): Double? =
    if (row.isNull(name)) null else row.optDouble(name).takeIf { it.isFinite() }

internal fun stringList(rows: JSONArray?): List<String> =
    if (rows == null) emptyList() else (0 until rows.length()).mapNotNull { index ->
        rows.optString(index).takeIf { it.isNotBlank() }
    }

/** The status the app answers for a route that has not landed on the server yet. Not a network
 * failure: the screen says the part is not on the phone yet instead of asking to try again. */
internal const val HIRING_ROUTE_MISSING = 501

// ---------------------------------------------------------------- the board

internal data class HiringStage(val key: String, val label: String)

/** One person on the board, or in the talent pool when [applicationId] is null.
 *
 * [version] is the application's own `updated_at`: the fence a move hands back so a colleague's
 * move is never overwritten. The board read does not carry it yet, and a move without a fence is
 * still a move, so it is nullable rather than required. */
internal data class HiringCandidate(
    val id: String,
    val applicationId: String?,
    val name: String,
    val line: String,
    val stageKey: String?,
    val stageLabel: String,
    val roleId: String?,
    val roleTitle: String?,
    val source: String?,
    val daysInStage: Int?,
    val match: Int?,
    val version: String?,
    val warm: Boolean,
) {
    val inPool: Boolean get() = applicationId == null
}

/** The hiring board as the server answered it: the stages, and who is on each. */
internal data class HiringBoard(
    val allowed: Boolean,
    val reason: String?,
    val stages: List<HiringStage>,
    val candidates: List<HiringCandidate>,
) {
    companion object {
        fun parse(body: String): HiringBoard {
            val root = JSONObject(body)
            val stages = root.optJSONArray("stages")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { stage ->
                    val key = stage.optString("key")
                    if (key.isBlank()) null else HiringStage(key, stage.optString("label").ifBlank { key })
                } }
            } ?: emptyList()
            val candidates = root.optJSONArray("candidates")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { row ->
                    val id = row.optString("id")
                    val name = row.optString("name")
                    if (id.isBlank() || name.isBlank()) null else HiringCandidate(
                        id = id,
                        applicationId = text(row, "applicationId"),
                        name = name,
                        line = row.optString("title").ifBlank { text(row, "roleTitle") ?: "" },
                        // Android's optString turns a JSON null into the four letters "null", so a
                        // candidate in the talent pool would vanish from every group. Ask isNull.
                        stageKey = text(row, "stageKey"),
                        stageLabel = text(row, "stageLabel") ?: "",
                        roleId = text(row, "roleId"),
                        roleTitle = text(row, "roleTitle"),
                        source = text(row, "source"),
                        daysInStage = intOrNull(row, "daysInStage"),
                        match = intOrNull(row, "match"),
                        version = text(row, "applicationVersion"),
                        warm = row.optBoolean("warm", false),
                    )
                } }
            } ?: emptyList()
            return HiringBoard(root.optBoolean("allowed", false), text(root, "reason"), stages, candidates)
        }
    }
}

/** The stages a move may land on: every stage the board holds except the one the card is in.
 * A candidate with no application has nowhere to move to; adding them to a board is a different
 * write, and the screen does not pretend it can. */
internal fun moveTargets(stages: List<HiringStage>, from: String?): List<HiringStage> =
    stages.filter { it.key != from }

// ---------------------------------------------------------------- filters

/** What the list is narrowed by. The stage chip is a separate choice on the pipeline; the rest is
 * the search box and the two pickers the candidates list adds. */
internal data class HiringFilters(
    val query: String = "",
    val stageKey: String? = null,
    val roleId: String? = null,
    val source: String? = null,
    val poolOnly: Boolean = false,
) {
    val isNarrowed: Boolean get() = query.isNotBlank() || stageKey != null || roleId != null ||
        source != null || poolOnly

    fun matches(row: HiringCandidate): Boolean {
        if (poolOnly && !row.inPool) return false
        if (stageKey != null && row.stageKey != stageKey) return false
        if (roleId != null && row.roleId != roleId) return false
        if (source != null && !row.source.equals(source, ignoreCase = true)) return false
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return listOfNotNull(row.name, row.line, row.roleTitle, row.source)
            .any { it.contains(needle, ignoreCase = true) }
    }
}

internal fun filterCandidates(rows: List<HiringCandidate>, filters: HiringFilters): List<HiringCandidate> =
    rows.filter(filters::matches)

/** The sources present on the board, for the picker. A source nobody arrived through is not an
 * option: an empty filter that matches nothing reads as a broken list. */
internal fun hiringSources(rows: List<HiringCandidate>): List<String> =
    rows.mapNotNull { it.source?.trim()?.takeIf(String::isNotEmpty) }
        .distinctBy { it.lowercase() }
        .sortedBy { it.lowercase() }

/** The roles present on the board, by id, with the title the row carries. */
internal fun hiringRoleOptions(rows: List<HiringCandidate>): List<Pair<String, String>> =
    rows.mapNotNull { row -> row.roleId?.let { id -> id to (row.roleTitle ?: row.line) } }
        .distinctBy { it.first }
        .sortedBy { it.second }

// ---------------------------------------------------------------- roles

internal data class HiringRole(
    val id: String,
    val title: String,
    val state: String,
    val city: String?,
    val seniority: String?,
    val department: String?,
    val salaryMin: Int?,
    val salaryMax: Int?,
    val vacancies: Int,
    val applicants: Int,
    val inOffer: Int,
    val filled: Int,
    val deadline: String?,
    val questionCount: Int?,
    val description: String?,
    val descriptionRich: Boolean,
    val version: String?,
    val canManage: Boolean,
) {
    /** The web's own card rule: a draft, or a live role nobody applied to, is the two a recruiter
     * should look at. Nothing else is flagged. */
    val needsAttention: Boolean
        get() = state == "draft" || (state == "published" && applicants == 0)

    val seatsLeft: Int get() = (vacancies - filled).coerceAtLeast(0)
}

internal data class HiringRoleList(
    val allowed: Boolean,
    val reason: String?,
    val canManage: Boolean,
    val roles: List<HiringRole>,
) {
    companion object {
        fun parse(body: String): HiringRoleList {
            val root = JSONObject(body)
            val roles = root.optJSONArray("roles")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let(::role) }
            } ?: emptyList()
            return HiringRoleList(root.optBoolean("allowed", false), text(root, "reason"),
                root.optBoolean("canManage", false), roles)
        }

        internal fun role(row: JSONObject): HiringRole? {
            val id = row.optString("id")
            val title = row.optString("title")
            if (id.isBlank() || title.isBlank()) return null
            val funnel = row.optJSONObject("funnel")
            return HiringRole(
                id = id,
                title = title,
                state = row.optString("state").ifBlank { "draft" },
                city = text(row, "city"),
                seniority = text(row, "seniority"),
                department = text(row, "department"),
                salaryMin = intOrNull(row, "salaryMin"),
                salaryMax = intOrNull(row, "salaryMax"),
                vacancies = row.optInt("vacancies", 1).coerceIn(0, 999),
                applicants = intOrNull(row, "applicationCount")
                    ?: funnel?.let { if (it.isNull("total")) null else it.optInt("total") } ?: 0,
                inOffer = funnel?.let { if (it.isNull("offer")) 0 else it.optInt("offer") } ?: 0,
                filled = funnel?.let { if (it.isNull("filled")) 0 else it.optInt("filled") } ?: 0,
                deadline = text(row, "deadline"),
                questionCount = intOrNull(row, "questionCount"),
                description = text(row, "description"),
                descriptionRich = row.optBoolean("descriptionRich", false),
                version = text(row, "updatedAt"),
                canManage = row.optBoolean("canManage", true),
            )
        }
    }
}

/** The four numbers above the roles grid, from the same rows the grid draws. */
internal data class RoleKpis(val open: Int, val seatsLeft: Int, val applicants: Int, val attention: Int)

internal fun roleKpis(rows: List<HiringRole>): RoleKpis {
    var open = 0; var seats = 0; var applicants = 0; var attention = 0
    for (row in rows) {
        if (row.state == "published") { open++; seats += row.seatsLeft }
        if (row.state != "closed" && row.state != "archived") applicants += row.applicants
        if (row.needsAttention) attention++
    }
    return RoleKpis(open, seats, applicants, attention)
}

/** "36k–50k EGP" — the web's own band line, thousands abbreviated, one bound open-ended, nothing
 * when neither bound is set. */
internal fun roleSalaryBand(min: Int?, max: Int?, unit: String, arabic: Boolean = false): String? {
    if (min == null && max == null) return null
    fun thousands(value: Int): String {
        val k = Math.round(value / 1000.0 * 10) / 10.0
        return if (k == Math.floor(k)) k.toInt().toString() else k.toString()
    }
    fun plain(value: Int) = if (value >= 1000) thousands(value) + "k" else value.toString()
    val suffix = if (unit.isBlank()) "" else " " + unit
    if (arabic && min != null && max != null && min >= 1000 && max >= 1000) {
        return thousands(min) + "–" + thousands(max) + " ألف" + suffix
    }
    if (min != null && max != null) return plain(min) + "–" + plain(max) + suffix
    return if (min != null) plain(min) + "+" + suffix else "≤" + plain(max ?: 0) + suffix
}

/** The web refuses a band whose floor is above its ceiling; so does the form, before it is sent. */
internal fun salaryRangeValid(min: Int?, max: Int?): Boolean =
    min == null || max == null || min <= max

internal const val ROLE_SALARY_MAX = 10_000_000

/** A starting point on the New role form: the prototype's five Egypt bands. A blueprint only fills
 * the fields; nothing is written until the person saves. */
internal data class RoleBlueprint(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val city: String,
    val seniority: String,
    val vacancies: Int,
    val salaryMin: Int,
    val salaryMax: Int,
    val category: String,
    val experience: String,
    val skills: List<String>,
)

internal val EGYPT_ROLE_BLUEPRINTS: List<RoleBlueprint> = listOf(
    RoleBlueprint("fullstack", "Full Stack Engineer", "مهندس برمجيات متكامل", "Maadi · Cairo",
        "Senior", 1, 36_000, 50_000, "Engineering", "4–6 yrs",
        listOf("TypeScript", "React", "Node.js", "PostgreSQL")),
    RoleBlueprint("designer", "Product Designer", "مصمم منتجات رقمية", "New Cairo",
        "Senior", 1, 34_000, 48_000, "Design", "3–5 yrs",
        listOf("Figma", "Design Systems", "RTL UX", "Prototyping")),
    RoleBlueprint("accountant", "Senior Accountant", "محاسب مالي أول", "Dokki · Giza",
        "Senior", 1, 24_000, 34_000, "Finance", "4–7 yrs",
        listOf("ETA Tax", "IFRS", "Excel", "Reconciliation")),
    RoleBlueprint("people", "People & Talent Specialist", "أخصائي موارد بشرية واستقطاب", "Sheikh Zayed",
        "Mid", 1, 20_000, 30_000, "People", "2–4 yrs",
        listOf("Technical Sourcing", "Egyptian Labor Law", "Onboarding", "Dina Screening")),
    RoleBlueprint("graphic", "Graphic Designer", "مصمم جرافيك", "New Cairo",
        "Mid", 1, 22_000, 34_000, "Design", "2–4 yrs",
        listOf("Adobe Illustrator", "Photoshop", "Branding", "Arabic Typography")),
)

internal val ROLE_SENIORITY = listOf("Junior", "Mid", "Senior", "Lead")

// ---------------------------------------------------------------- hiring links

/** One careers link, and the state a person actually sees: a role's deadline or archive closes a
 * campaign that was left active, so the effective state leads, not the stored one. */
internal data class HiringLinkRow(
    val id: String,
    val roleId: String,
    val roleTitle: String,
    val label: String,
    val channel: String,
    val campaignState: String,
    val effective: String,
    val publicPath: String,
    val applications: Int,
    val isDefault: Boolean,
) {
    val campaignActive: Boolean get() = campaignState == "active"
    val live: Boolean get() = effective == "active" && publicPath.isNotBlank()
}

internal data class HiringLinkList(val allowed: Boolean, val orgName: String, val links: List<HiringLinkRow>) {
    companion object {
        fun parse(body: String): HiringLinkList {
            val root = JSONObject(body)
            val links = root.optJSONArray("links")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { row ->
                    val id = row.optString("id")
                    if (id.isBlank()) null else HiringLinkRow(
                        id = id,
                        roleId = row.optString("roleId"),
                        roleTitle = row.optString("roleTitle"),
                        label = row.optString("label").ifBlank { row.optString("roleTitle") },
                        channel = row.optString("channel"),
                        campaignState = row.optString("campaignState"),
                        effective = row.optString("effective"),
                        publicPath = text(row, "publicPath") ?: "",
                        applications = row.optInt("totalApplications", 0),
                        isDefault = row.optBoolean("isDefault", false),
                    )
                } }
            } ?: emptyList()
            return HiringLinkList(root.optBoolean("allowed", false), root.optString("orgName"), links)
        }
    }
}

internal val HIRING_LINK_CHANNELS = listOf("Careers page", "LinkedIn", "WhatsApp", "Facebook",
    "Referral", "Email", "Walk-in", "Other")

/** The absolute address a link opens. The public path the server sends is relative; a phone has no
 * window.location to ask, so the careers host is the one the web publishes. */
internal const val HIRING_PUBLIC_ORIGIN = "https://thefive.space"

internal fun hiringLinkUrl(publicPath: String): String {
    if (publicPath.isBlank()) return ""
    if (publicPath.startsWith("http://") || publicPath.startsWith("https://")) return publicPath
    return HIRING_PUBLIC_ORIGIN + (if (publicPath.startsWith("/")) publicPath else "/" + publicPath)
}

// ---------------------------------------------------------------- interviews

internal data class HiringInterview(
    val id: String,
    val applicationId: String?,
    val candidateName: String,
    val roleTitle: String?,
    val kind: String,
    val startsAt: String,
    val minutes: Int,
    val panelists: List<String>,
    val status: String,
    val location: String?,
) {
    val cancelled: Boolean get() = status == "cancelled"
}

internal data class HiringInterviewList(val allowed: Boolean, val items: List<HiringInterview>) {
    companion object {
        fun parse(body: String): HiringInterviewList {
            val root = JSONObject(body)
            val items = root.optJSONArray("items")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { row ->
                    val id = row.optString("id")
                    val name = row.optString("candidateName")
                    if (id.isBlank() || name.isBlank()) null else HiringInterview(
                        id = id,
                        applicationId = text(row, "applicationId"),
                        candidateName = name,
                        roleTitle = text(row, "roleTitle"),
                        kind = row.optString("kind").ifBlank { "interview" },
                        startsAt = row.optString("startsAt"),
                        minutes = row.optInt("minutes", 30).coerceIn(5, 480),
                        panelists = stringList(row.optJSONArray("panelists")),
                        status = row.optString("status").ifBlank { "proposed" },
                        location = text(row, "location"),
                    )
                } }
            } ?: emptyList()
            return HiringInterviewList(root.optBoolean("allowed", false), items)
        }
    }
}

internal val INTERVIEW_KINDS = listOf("HR screen", "Technical", "Final")

internal fun parseHiringInstant(value: String, zone: ZoneId = ZoneId.systemDefault()): LocalDateTime? =
    try {
        Instant.parse(value).atZone(zone).toLocalDateTime()
    } catch (_: DateTimeParseException) {
        try {
            LocalDateTime.parse(value)
        } catch (_: DateTimeParseException) {
            null
        }
    }

private val hiringTimeFormat = DateTimeFormatter.ofPattern("HH:mm")

internal fun interviewWhen(startsAt: String, zone: ZoneId = ZoneId.systemDefault()): String {
    val at = parseHiringInstant(startsAt, zone) ?: return startsAt
    val today = LocalDate.now(zone)
    val day = when (at.toLocalDate()) {
        today -> ""
        today.plusDays(1) -> "+1"
        else -> at.format(DateTimeFormatter.ofPattern("d MMM"))
    }
    val time = at.format(hiringTimeFormat)
    return if (day.isEmpty()) time else day + " · " + time
}

/** A clash is the same candidate, or a panelist the two slots share, in overlapping minutes.
 * Nothing here invents a person's calendar: it only reads the interviews the server sent. */
internal fun interviewConflicts(
    rows: List<HiringInterview>,
    candidateName: String,
    panelists: List<String>,
    startsAt: LocalDateTime,
    minutes: Int,
    zone: ZoneId = ZoneId.systemDefault(),
): List<HiringInterview> {
    val end = startsAt.plusMinutes(minutes.toLong())
    val mine = panelists.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    val candidate = candidateName.trim().lowercase()
    return rows.filter { row ->
        if (row.cancelled) return@filter false
        val at = parseHiringInstant(row.startsAt, zone) ?: return@filter false
        val rowEnd = at.plusMinutes(row.minutes.toLong())
        val overlaps = at < end && rowEnd > startsAt
        if (!overlaps) return@filter false
        val sameCandidate = candidate.isNotEmpty() && row.candidateName.trim().lowercase() == candidate
        val sharedPanelist = row.panelists.any { it.trim().lowercase() in mine }
        sameCandidate || sharedPanelist
    }
}

// ---------------------------------------------------------------- Dina interviews

internal data class DinaInterviewRow(
    val id: String,
    val candidateName: String,
    val roleTitle: String?,
    val state: String,
    val score: Int?,
    val at: String?,
    val reviewPath: String?,
)

internal data class DinaInterviewList(val allowed: Boolean, val items: List<DinaInterviewRow>) {
    companion object {
        fun parse(body: String): DinaInterviewList {
            val root = JSONObject(body)
            val items = root.optJSONArray("items")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { row ->
                    val id = row.optString("id")
                    val name = row.optString("candidateName")
                    if (id.isBlank() || name.isBlank()) null else DinaInterviewRow(
                        id = id,
                        candidateName = name,
                        roleTitle = text(row, "roleTitle"),
                        state = row.optString("state").ifBlank { "invited" },
                        score = intOrNull(row, "score"),
                        at = text(row, "at"),
                        reviewPath = text(row, "reviewPath"),
                    )
                } }
            } ?: emptyList()
            return DinaInterviewList(root.optBoolean("allowed", false), items)
        }
    }
}

// ---------------------------------------------------------------- archive

internal data class ArchivedCandidate(val id: String, val name: String, val roleTitle: String?, val archivedAt: String?)

internal data class ArchivedRole(val id: String, val title: String, val archivedAt: String?)

internal data class HiringArchive(
    val allowed: Boolean,
    val candidates: List<ArchivedCandidate>,
    val roles: List<ArchivedRole>,
) {
    companion object {
        fun parse(body: String): HiringArchive {
            val root = JSONObject(body)
            val candidates = root.optJSONArray("candidates")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { row ->
                    val id = row.optString("id")
                    val name = row.optString("name")
                    if (id.isBlank() || name.isBlank()) null
                    else ArchivedCandidate(id, name, text(row, "roleTitle"), text(row, "archivedAt"))
                } }
            } ?: emptyList()
            val roles = root.optJSONArray("roles")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { row ->
                    val id = row.optString("id")
                    val title = row.optString("title")
                    if (id.isBlank() || title.isBlank()) null
                    else ArchivedRole(id, title, text(row, "archivedAt"))
                } }
            } ?: emptyList()
            return HiringArchive(root.optBoolean("allowed", false), candidates, roles)
        }
    }
}

// ---------------------------------------------------------------- import

/** What a CV read back as. Every field is optional: a CV that yields only a name is still a
 * candidate worth creating, and the form lets the person fill the rest. */
internal data class CvDraft(
    val name: String,
    val email: String?,
    val phone: String?,
    val title: String?,
    val city: String?,
    val skills: List<String>,
    val years: Int?,
) {
    companion object {
        fun parse(body: String): CvDraft {
            val root = JSONObject(body)
            val draft = root.optJSONObject("parsed") ?: root.optJSONObject("candidate") ?: JSONObject()
            return CvDraft(
                name = draft.optString("name").trim(),
                email = text(draft, "email"),
                phone = text(draft, "phone"),
                title = text(draft, "title"),
                city = text(draft, "city"),
                skills = stringList(draft.optJSONArray("skills")),
                years = intOrNull(draft, "years"),
            )
        }
    }
}

internal const val CV_TEXT_MAX = 40_000

/** The CV text is the one thing the person types here; the rest the server reads. A blank paste and
 * a paste over the route's own limit are refused before the request is made. */
internal fun cvTextProblem(cvText: String): Int = when {
    cvText.isBlank() -> space.thefive.hr.R.string.mobile_hiring_import_empty
    cvText.length > CV_TEXT_MAX -> space.thefive.hr.R.string.mobile_hiring_import_long
    else -> 0
}

// ---------------------------------------------------------------- the gateway

/** Every read and write the hiring screens make, one method per mobile route.
 *
 * The paths are the phone's own API (`/api/mobile/v1/...`), reached through `session.call`, so a
 * screen never builds a request of its own and a new route needs no shared transport change. A
 * route that has not landed yet answers 404, and the screens say the part is not on the phone
 * rather than showing an empty list.
 *
 * The two writes that can be replayed — a move and a booking — carry their idempotency key in the
 * body, because the call hook sends no headers of its own. */
internal interface HiringGateway {
    /** GET /api/mobile/v1/hiring */
    suspend fun board(): MobileHttpResult

    /** POST /api/mobile/v1/hiring/applications/{applicationId}/stage
     *  body {toStage, expectedFromStage, expectedVersion, idempotencyKey} */
    suspend fun moveCandidate(applicationId: String, toStage: String, fromStage: String?,
        version: String?, key: String): MobileHttpResult

    /** POST /api/mobile/v1/hiring/candidates/{candidateId}/archive body {restore} */
    suspend fun archiveCandidate(candidateId: String, restore: Boolean): MobileHttpResult

    /** GET /api/mobile/v1/hiring/roles */
    suspend fun roles(): MobileHttpResult

    /** POST /api/mobile/v1/hiring/roles */
    suspend fun createRole(body: String): MobileHttpResult

    /** PATCH /api/mobile/v1/hiring/roles/{roleId} */
    suspend fun saveRole(roleId: String, body: String): MobileHttpResult

    /** POST /api/mobile/v1/hiring/roles/{roleId}/state body {action, expectedVersion} */
    suspend fun roleState(roleId: String, action: String, version: String?): MobileHttpResult

    /** GET /api/mobile/v1/hiring/links */
    suspend fun links(): MobileHttpResult

    /** POST /api/mobile/v1/hiring/links body {roleId, label, channel} */
    suspend fun createLink(body: String): MobileHttpResult

    /** POST /api/mobile/v1/hiring/links/{linkId}/status body {status} */
    suspend fun setLinkStatus(linkId: String, status: String): MobileHttpResult

    /** GET /api/mobile/v1/hiring/interviews */
    suspend fun interviews(): MobileHttpResult

    /** POST /api/mobile/v1/hiring/interviews (the body carries its idempotencyKey) */
    suspend fun scheduleInterview(body: String, key: String): MobileHttpResult

    /** POST /api/mobile/v1/hiring/interviews/{id}/cancel */
    suspend fun cancelInterview(id: String): MobileHttpResult

    /** GET /api/mobile/v1/hiring/dina */
    suspend fun dina(): MobileHttpResult

    /** GET /api/mobile/v1/hiring/archive */
    suspend fun archive(): MobileHttpResult

    /** POST /api/mobile/v1/hiring/import body {filename, mime, base64} */
    suspend fun importCv(filename: String, mime: String, bytes: ByteArray): MobileHttpResult
}

/** The gateway the app uses: one `session.call` per route, and no request built anywhere else.
 *
 * Every id that lands in a path is a UUID the board or the roles read handed us, and it is checked
 * against that shape before it is put in a URL. */
internal class SessionHiringGateway(private val session: MobileSession) : HiringGateway {
    private fun id(value: String): String {
        require(mobilePunchKey.matches(value)) { "hiring_id" }
        return value
    }

    override suspend fun board(): MobileHttpResult = session.call("/api/mobile/v1/hiring")

    override suspend fun moveCandidate(applicationId: String, toStage: String, fromStage: String?,
        version: String?, key: String): MobileHttpResult {
        require(toStage.isNotBlank() && toStage.length <= 64) { "hiring_stage" }
        return session.call("/api/mobile/v1/hiring/applications/" + id(applicationId) + "/stage", "POST",
            hiringJson("toStage" to toStage, "expectedFromStage" to fromStage,
                "expectedVersion" to version, "idempotencyKey" to key))
    }

    override suspend fun archiveCandidate(candidateId: String, restore: Boolean): MobileHttpResult =
        session.call("/api/mobile/v1/hiring/candidates/" + id(candidateId) + "/archive", "POST",
            hiringJson("restore" to restore))

    override suspend fun roles(): MobileHttpResult = session.call("/api/mobile/v1/hiring/roles")

    override suspend fun createRole(body: String): MobileHttpResult =
        session.call("/api/mobile/v1/hiring/roles", "POST", body)

    override suspend fun saveRole(roleId: String, body: String): MobileHttpResult =
        session.call("/api/mobile/v1/hiring/roles/" + id(roleId), "PATCH", body)

    override suspend fun roleState(roleId: String, action: String, version: String?): MobileHttpResult {
        require(action in setOf("publish", "unpublish", "close", "reopen", "archive", "restore")) { "hiring_role_action" }
        return session.call("/api/mobile/v1/hiring/roles/" + id(roleId) + "/state", "POST",
            hiringJson("action" to action, "expectedVersion" to version))
    }

    override suspend fun links(): MobileHttpResult = session.call("/api/mobile/v1/hiring/links")

    override suspend fun createLink(body: String): MobileHttpResult =
        session.call("/api/mobile/v1/hiring/links", "POST", body)

    override suspend fun setLinkStatus(linkId: String, status: String): MobileHttpResult {
        require(status == "active" || status == "paused") { "hiring_link_status" }
        return session.call("/api/mobile/v1/hiring/links/" + id(linkId) + "/status", "POST",
            hiringJson("status" to status))
    }

    override suspend fun interviews(): MobileHttpResult = session.call("/api/mobile/v1/hiring/interviews")

    override suspend fun scheduleInterview(body: String, key: String): MobileHttpResult {
        val withKey = JSONObject(body).put("idempotencyKey", key).toString()
        return session.call("/api/mobile/v1/hiring/interviews", "POST", withKey)
    }

    override suspend fun cancelInterview(id: String): MobileHttpResult =
        session.call("/api/mobile/v1/hiring/interviews/" + id(id) + "/cancel", "POST", "{}")

    override suspend fun dina(): MobileHttpResult = session.call("/api/mobile/v1/hiring/dina")

    override suspend fun archive(): MobileHttpResult = session.call("/api/mobile/v1/hiring/archive")

    override suspend fun importCv(filename: String, mime: String, bytes: ByteArray): MobileHttpResult {
        require(bytes.isNotEmpty() && bytes.size <= 2_000_000) { "hiring_import_size" }
        val body = hiringJson("filename" to filename, "mime" to mime,
            "base64" to java.util.Base64.getEncoder().encodeToString(bytes))
        return session.call("/api/mobile/v1/hiring/import", "POST", body)
    }
}

// ---------------------------------------------------------------- idempotency

/** A key for one write, made once and kept across retries of that same write. A fresh key per tap
 * would make the server's replay check useless. */
internal fun hiringKey(): String = java.util.UUID.randomUUID().toString()

internal fun salaryText(value: String): Int? {
    val digits = value.filter(Char::isDigit)
    if (digits.isEmpty() || digits.length > 8) return null
    return digits.toIntOrNull()?.takeIf { it in 0..ROLE_SALARY_MAX }
}

internal fun LocalTime.toServerTime(): String = format(DateTimeFormatter.ofPattern("HH:mm"))
