package space.thefive.hr.mobile

import org.json.JSONArray
import org.json.JSONObject

/** A file that travels with a chat message. `kind` is `image` or `file`; the server decides. */
internal data class Lane6Attachment(val id: String, val name: String, val kind: String, val size: Long?) {
    val isImage: Boolean get() = kind == "image"
    companion object {
        fun parse(row: JSONObject): Lane6Attachment {
            val id = row.getString("id")
            require(mobilePeopleId.matches(id))
            val kind = row.optString("kind", "file")
            require(kind == "image" || kind == "file")
            return Lane6Attachment(id, row.getString("name"), kind,
                if (row.isNull("size")) null else row.optLong("size"))
        }
    }
}

/** One line in a conversation. A deleted line keeps its place with a null body. */
internal data class Lane6Message(
    val id: String,
    val authorId: String?,
    val author: String,
    val body: String?,
    val at: String?,
    val mine: Boolean,
    val mentionsMe: Boolean,
    val mentions: List<String>,
    val attachments: List<Lane6Attachment>,
    val system: Boolean,
) {
    companion object {
        fun parse(row: JSONObject): Lane6Message {
            val id = row.getString("id")
            require(mobilePunchKey.matches(id))
            val mentions = row.optJSONArray("mentions") ?: JSONArray()
            require(mentions.length() <= 50)
            val files = row.optJSONArray("attachments") ?: JSONArray()
            require(files.length() <= 10)
            return Lane6Message(
                id = id,
                authorId = if (row.isNull("authorId")) null else row.getString("authorId"),
                author = row.optString("author", ""),
                body = if (row.isNull("body")) null else row.getString("body"),
                at = if (row.isNull("at")) null else row.getString("at"),
                mine = row.optBoolean("mine", false),
                mentionsMe = row.optBoolean("mentionsMe", false),
                mentions = (0 until mentions.length()).map { mentions.getString(it) },
                attachments = (0 until files.length()).map { Lane6Attachment.parse(files.getJSONObject(it)) },
                system = row.optBoolean("system", false),
            )
        }
    }
}

internal data class Lane6Conversation(
    val id: String,
    val title: String,
    val kind: String,
    val unread: Int,
    val mentions: Int,
    val members: Int,
    val last: String?,
    val lastAt: String?,
) {
    val isChannel: Boolean get() = kind == "channel"
    companion object {
        fun parse(row: JSONObject): Lane6Conversation {
            val id = row.getString("id")
            require(mobilePunchKey.matches(id))
            val kind = row.optString("kind", "channel")
            require(kind == "channel" || kind == "direct" || kind == "team")
            return Lane6Conversation(
                id = id,
                title = row.optString("title", ""),
                kind = kind,
                unread = row.optInt("unread", 0).coerceIn(0, 9999),
                mentions = row.optInt("mentions", 0).coerceIn(0, 9999),
                members = row.optInt("members", 0).coerceAtLeast(0),
                last = if (row.isNull("last")) null else row.getString("last"),
                lastAt = if (row.isNull("lastAt")) null else row.getString("lastAt"),
            )
        }
    }
}

internal data class Lane6TeamsOverview(val conversations: List<Lane6Conversation>, val unread: Int, val mentions: Int) {
    companion object {
        fun parse(body: String, workplace: String): Lane6TeamsOverview {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val rows = json.getJSONArray("conversations")
            require(rows.length() <= 50)
            val items = (0 until rows.length()).map { Lane6Conversation.parse(rows.getJSONObject(it)) }
            require(items.map { it.id }.distinct().size == items.size)
            return Lane6TeamsOverview(items, json.optInt("unread", 0), json.optInt("mentions", 0))
        }
    }
}

internal data class Lane6Thread(
    val conversationId: String,
    val title: String,
    val canPost: Boolean,
    val messages: List<Lane6Message>,
    val members: List<Lane6Member>,
) {
    companion object {
        fun parse(body: String, workplace: String, expected: String): Lane6Thread {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace && json.getString("conversationId") == expected)
            val rows = json.getJSONArray("messages")
            require(rows.length() <= 50)
            val items = (0 until rows.length()).map { Lane6Message.parse(rows.getJSONObject(it)) }
            require(items.map { it.id }.distinct().size == items.size)
            val memberRows = json.optJSONArray("members") ?: JSONArray()
            require(memberRows.length() <= 100)
            val members = (0 until memberRows.length()).map { Lane6Member.parse(memberRows.getJSONObject(it)) }
            return Lane6Thread(expected, json.optString("title", ""), json.optBoolean("canPost", true),
                items, members)
        }
    }
}

internal data class Lane6Member(val id: String, val name: String, val role: String) {
    companion object {
        fun parse(row: JSONObject): Lane6Member {
            val id = row.getString("id")
            require(mobilePeopleId.matches(id))
            return Lane6Member(id, row.optString("name", ""), row.optString("role", "employee"))
        }
    }
}

internal data class Lane6Channel(val id: String, val name: String, val isPrivate: Boolean, val members: Int) {
    companion object {
        fun parse(row: JSONObject): Lane6Channel {
            val id = row.getString("id")
            require(mobilePunchKey.matches(id))
            return Lane6Channel(id, row.getString("name"), row.optBoolean("private", false),
                row.optInt("members", 0).coerceAtLeast(0))
        }
    }
}

internal data class Lane6TeamsAdmin(
    val members: List<Lane6Member>,
    val channels: List<Lane6Channel>,
    val canManage: Boolean,
) {
    companion object {
        fun parse(body: String, workplace: String): Lane6TeamsAdmin {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val members = json.getJSONArray("members")
            val channels = json.getJSONArray("channels")
            require(members.length() <= 100 && channels.length() <= 100)
            val people = (0 until members.length()).map { Lane6Member.parse(members.getJSONObject(it)) }
            val rooms = (0 until channels.length()).map { Lane6Channel.parse(channels.getJSONObject(it)) }
            require(people.map { it.id }.distinct().size == people.size)
            require(rooms.map { it.id }.distinct().size == rooms.size)
            return Lane6TeamsAdmin(people, rooms, json.optBoolean("canManage", false))
        }
    }
}

/** A document this person may attach to a message. Read from the same library the web offers. */
internal data class Lane6Attachable(val id: String, val name: String, val kind: String, val size: Long?) {
    companion object {
        fun parse(body: String, workplace: String): List<Lane6Attachable> {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val rows = json.getJSONArray("documents")
            require(rows.length() <= 50)
            val items = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val id = row.getString("id")
                require(mobilePeopleId.matches(id))
                Lane6Attachable(id, row.getString("name"), row.optString("kind", "file"),
                    if (row.isNull("size")) null else row.optLong("size"))
            }
            require(items.map { it.id }.distinct().size == items.size)
            return items
        }
    }
}

/** What a mention picker offers: the people in this conversation. */
internal fun mentionQuery(text: String): String? {
    val at = text.lastIndexOf('@')
    if (at < 0) return null
    val rest = text.substring(at + 1)
    if (rest.any { it.isWhitespace() }) return null
    return rest
}

/** The message body with the picked person written in, keeping the space the picker needs. */
internal fun insertMention(draft: String, name: String): String {
    val at = draft.lastIndexOf('@')
    if (at < 0) return draft + "@" + name + " "
    return draft.substring(0, at) + "@" + name + " "
}

/** Everyone a mention should reach, taken from the body rather than from a hidden list. */
internal fun mentionedNames(draft: String, people: List<String>): List<String> =
    people.filter { draft.contains("@" + it) }.distinct()

internal fun lane6Size(bytes: Long?): String? {
    if (bytes == null || bytes < 0) return null
    if (bytes < 1024) return bytes.toString() + " B"
    if (bytes < 1024 * 1024) return (bytes / 1024).toString() + " KB"
    return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}
