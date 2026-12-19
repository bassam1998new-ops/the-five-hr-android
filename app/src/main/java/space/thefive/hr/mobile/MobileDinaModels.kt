package space.thefive.hr.mobile

import org.json.JSONObject

/** One frame of Dina's answer stream. The server sends newline-delimited `data:` JSON. */
internal sealed class DinaEvent {
    data class Delta(val text: String) : DinaEvent()
    data class Retract(val text: String) : DinaEvent()
    data class Failed(val code: String) : DinaEvent()
    data class Finished(val chatId: String?) : DinaEvent()
    data class Chat(val chatId: String) : DinaEvent()
}

internal data class DinaTurn(val user: Boolean, val text: String, val streaming: Boolean = false)

internal const val DINA_MESSAGE_MAX = 4000

internal fun parseDinaFrame(raw: String): DinaEvent? {
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    val type = json.optString("type")
    val chatId = if (json.isNull("chatId")) null else json.optString("chatId").takeIf { it.isNotBlank() }
    return when (type) {
        "delta" -> json.optString("text").takeIf { it.isNotEmpty() }?.let { DinaEvent.Delta(it) }
        "retract" -> DinaEvent.Retract(json.optString("text"))
        "done", "succeeded" -> DinaEvent.Finished(chatId)
        "cancelled" -> DinaEvent.Failed("cancelled")
        "error", "failed" -> DinaEvent.Failed(json.optString("code").ifBlank { "error" })
        "heartbeat", "estimate", "reserved", "started", "tool_started", "tool_done", "tool_progress", "citation" ->
            chatId?.let { DinaEvent.Chat(it) }
        else -> chatId?.let { DinaEvent.Chat(it) }
    }
}

/** A delta continues the answer that is still streaming; a new answer starts its own turn. */
internal fun applyDinaEvent(turns: List<DinaTurn>, event: DinaEvent): List<DinaTurn> = when (event) {
    is DinaEvent.Delta -> {
        val last = turns.lastOrNull()
        if (last != null && !last.user && last.streaming) {
            turns.dropLast(1) + last.copy(text = last.text + event.text)
        } else turns + DinaTurn(false, event.text, streaming = true)
    }
    is DinaEvent.Retract -> {
        val last = turns.lastOrNull()
        if (last != null && !last.user) turns.dropLast(1) + last.copy(text = event.text) else turns
    }
    is DinaEvent.Finished, is DinaEvent.Failed ->
        turns.mapIndexed { index, turn -> if (index == turns.lastIndex && !turn.user) turn.copy(streaming = false) else turn }
    is DinaEvent.Chat -> turns
}

internal fun dinaRequestBody(text: String, chatId: String?, requestKey: String, locale: String): String {
    require(text.isNotBlank() && text.length <= DINA_MESSAGE_MAX) { "dina_text_invalid" }
    require(mobilePunchKey.matches(requestKey)) { "dina_key_invalid" }
    val body = JSONObject().put("text", text).put("requestKey", requestKey).put("locale", locale)
    if (chatId != null && mobilePunchKey.matches(chatId)) body.put("chatId", chatId)
    return body.toString()
}
