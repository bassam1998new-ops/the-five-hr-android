package space.thefive.hr.mobile

import org.junit.Assert.*
import org.junit.Test

class MobileDinaModelsTest {
    private val key = "9f8f8f8f-8f8f-4f8f-8f8f-8f8f8f8f8f8f"

    @Test fun readsTheFramesTheServerSends() {
        assertEquals(DinaEvent.Delta("Hello"), parseDinaFrame("""{"type":"delta","text":"Hello","seq":3}"""))
        assertEquals(DinaEvent.Retract(""), parseDinaFrame("""{"type":"retract","text":""}"""))
        assertEquals(DinaEvent.Failed("quota"), parseDinaFrame("""{"type":"error","code":"quota"}"""))
        assertEquals(DinaEvent.Finished("chat-1"), parseDinaFrame("""{"type":"done","chatId":"chat-1"}"""))
        assertEquals(DinaEvent.Chat("chat-1"), parseDinaFrame("""{"type":"started","chatId":"chat-1"}"""))
        assertNull(parseDinaFrame("""{"type":"heartbeat"}"""))
        assertNull(parseDinaFrame("not json"))
        assertNull(parseDinaFrame("""{"type":"delta","text":""}"""))
    }

    @Test fun aDeltaContinuesTheAnswerThatIsStillStreaming() {
        var turns = applyDinaEvent(emptyList(), DinaEvent.Delta("Your team"))
        turns = applyDinaEvent(turns, DinaEvent.Delta(" has 3"))
        assertEquals(1, turns.size)
        assertEquals("Your team has 3", turns[0].text)
        assertTrue(turns[0].streaming)
        turns = applyDinaEvent(turns, DinaEvent.Finished(null))
        assertFalse(turns[0].streaming)
        turns = applyDinaEvent(turns, DinaEvent.Delta("A second answer"))
        assertEquals(2, turns.size)
        assertEquals("A second answer", turns[1].text)
    }

    @Test fun theUserLineIsNeverRewritten() {
        val turns = listOf(DinaTurn(true, "Who is late?"), DinaTurn(false, "Nobody", streaming = true))
        val retracted = applyDinaEvent(turns, DinaEvent.Retract(""))
        assertEquals("", retracted[1].text)
        assertEquals("Who is late?", retracted[0].text)
        val closed = applyDinaEvent(retracted, DinaEvent.Failed("error"))
        assertFalse(closed[1].streaming)
        assertTrue(closed[0].user)
    }

    @Test fun theRequestBodyCarriesOnlyWhatTheServerNeeds() {
        val body = dinaRequestBody("Who is late?", null, key, "en")
        assertTrue(body.contains("\"text\":\"Who is late?\""))
        assertTrue(body.contains("\"requestKey\":\"$key\""))
        assertFalse(body.contains("chatId"))
        val withChat = dinaRequestBody("And tomorrow?", key, key, "ar")
        assertTrue(withChat.contains("\"chatId\":\"$key\""))
        assertTrue(withChat.contains("\"locale\":\"ar\""))
    }

    @Test fun refusesAnEmptyOrOversizedMessage() {
        assertThrows(IllegalArgumentException::class.java) { dinaRequestBody("   ", null, key, "en") }
        assertThrows(IllegalArgumentException::class.java) {
            dinaRequestBody("x".repeat(DINA_MESSAGE_MAX + 1), null, key, "en")
        }
        assertThrows(IllegalArgumentException::class.java) { dinaRequestBody("hi", null, "not-a-key", "en") }
    }
}
