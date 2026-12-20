package space.thefive.hr.mobile

import org.json.JSONObject

/** A room on the office floor, at the place the published layout put it. */
internal data class FloorRoom(val id: String, val name: String, val description: String, val kind: String,
    val privacy: String, val capacity: Int, val x: Int, val y: Int, val width: Int, val height: Int,
    val occupants: List<String>) {
    val restricted: Boolean get() = privacy == "restricted"
}

/** One person the office knows about, and the room they are in when presence is live. */
internal data class FloorPerson(val employeeId: String, val name: String, val roomId: String?,
    val available: Boolean, val position: String?)

internal data class OfficeRecording(val id: String, val title: String, val room: String?, val at: String?,
    val url: String?)

/**
 * The office, as far as a phone can honestly draw it.
 *
 * The floor and the rooms come from the published layout, so they are real. Presence is only shown
 * when the server says it is live: the office has no live presence yet (the web renders everyone as
 * offline for the same reason), and drawing people into rooms nobody told us about would be the one
 * thing this screen must never do.
 */
internal data class OfficeFloor(val visible: Boolean, val reason: String?, val canSetup: Boolean,
    val spaceName: String?, val floorWidth: Int, val floorHeight: Int, val hasLayout: Boolean,
    val rooms: List<FloorRoom>, val directory: List<FloorPerson>, val presenceLive: Boolean,
    val recordings: List<OfficeRecording>) {
    val occupants: Map<String, List<String>>
        get() = rooms.associate { room -> room.id to room.occupants }

    companion object {
        private fun room(row: JSONObject): FloorRoom? {
            val id = row.optString("id")
            val name = row.optString("name")
            if (id.isBlank() || name.isBlank()) return null
            val occupants = row.optJSONArray("occupants")?.let { list ->
                (0 until list.length()).mapNotNull { list.optJSONObject(it)?.optString("name") }
                    .filter { it.isNotBlank() }
            } ?: emptyList()
            return FloorRoom(id, name, row.optString("description"), row.optString("kind", "open"),
                row.optString("privacy", "open"), row.optInt("capacity", 4).coerceIn(1, 500),
                row.optInt("worldX", 0), row.optInt("worldY", 0),
                row.optInt("worldWidth", 0), row.optInt("worldHeight", 0), occupants)
        }

        private fun person(row: JSONObject): FloorPerson? {
            val id = row.optString("employeeId").ifBlank { row.optString("id") }
            val name = row.optString("name")
            if (id.isBlank() || name.isBlank()) return null
            return FloorPerson(id, name, row.optString("roomId").ifBlank { null },
                row.optBoolean("available", false), row.optString("position").ifBlank { null })
        }

        fun parse(body: String, workplace: String): OfficeFloor {
            val root = JSONObject(body)
            val org = root.optString("orgId")
            require(org.isEmpty() || org == workplace) { "wrong_workspace" }
            val space = root.optJSONArray("spaces")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                    .firstOrNull { it.optBoolean("enabled", false) }?.optString("name")?.ifBlank { null }
            }
            val floor = root.optJSONObject("floor")
            val roomRows = floor?.optJSONArray("rooms") ?: root.optJSONArray("rooms")
            val rooms = roomRows?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { r -> room(r) } }
            } ?: emptyList()
            val presence = root.optJSONObject("presence")
            val live = presence?.optBoolean("live", false) ?: false
            val people = presence?.optJSONArray("people")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { r -> person(r) } }
            } ?: emptyList()
            val directory = root.optJSONArray("directory")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { r -> person(r) } }
            } ?: emptyList()
            val recordings = root.optJSONArray("recordings")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { r ->
                    val id = r.optString("id")
                    val title = r.optString("title").ifBlank { r.optString("name") }
                    if (id.isBlank() || title.isBlank()) null
                    else OfficeRecording(id, title, r.optString("room").ifBlank { null },
                        r.optString("at").ifBlank { null }, r.optString("url").ifBlank { null })
                } }
            } ?: emptyList()
            val hasLayout = rooms.isNotEmpty() && rooms.all { it.width > 0 && it.height > 0 }
            return OfficeFloor(root.optBoolean("visible", false), root.optString("reason").ifBlank { null },
                root.optBoolean("canSetup", false), space,
                floor?.optInt("width", 0) ?: 0, floor?.optInt("height", 0) ?: 0, hasLayout,
                rooms, directory.ifEmpty { people }, live, recordings)
        }
    }
}

/** A room's presence line: only ever what the server said, and "not live" when it said nothing. */
internal fun OfficeFloor.roomPresence(room: FloorRoom): List<String> =
    if (!presenceLive) emptyList() else room.occupants
