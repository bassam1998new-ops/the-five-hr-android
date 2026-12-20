package space.thefive.hr.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class Lane6ChatModelsTest {
    private val org = "org-1"
    private val room = "11111111-1111-1111-1111-111111111111"
    private val person = "22222222-2222-2222-2222-222222222222"

    private fun overview(body: String = """{"orgId":"$org","unread":3,"mentions":1,"conversations":[""" +
        """{"id":"$room","title":"#hr","kind":"channel","unread":2,"mentions":1,"members":12,""" +
        """"last":"Sara: payslips are out","lastAt":"2026-12-20T07:40:00Z"},""" +
        """{"id":"33333333-3333-3333-3333-333333333333","title":"Sara","kind":"direct","unread":1}""" +
        """]}"""): String = body

    @Test fun readsConversationsAndTotals() {
        val list = Lane6TeamsOverview.parse(overview(), org)
        assertEquals(2, list.conversations.size)
        assertEquals(3, list.unread)
        assertEquals(1, list.mentions)
        assertEquals("#hr", list.conversations[0].title)
        assertTrue(list.conversations[0].isChannel)
        assertFalse(list.conversations[1].isChannel)
        assertEquals(1, list.conversations[1].unread)
        assertEquals(0, list.conversations[1].members)
        assertNull(list.conversations[1].last)
    }

    @Test fun rejectsAnotherWorkspaceOrDuplicateRoom() {
        assertThrows(IllegalArgumentException::class.java) {
            Lane6TeamsOverview.parse(overview().replace("\"orgId\":\"$org\"", "\"orgId\":\"org-2\""), org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Lane6TeamsOverview.parse("""{"orgId":"$org","conversations":[{"id":"$room"},{"id":"$room"}]}""", org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Lane6TeamsOverview.parse("""{"orgId":"$org","conversations":[{"id":"not-a-uuid"}]}""", org)
        }
    }

    private fun thread(messages: String): String =
        """{"orgId":"$org","conversationId":"$room","title":"#hr","canPost":true,""" +
            """"members":[{"id":"$person","name":"Sara Hassan","role":"hr"}],"messages":$messages}"""

    @Test fun readsMentionsAndAttachments() {
        val parsed = Lane6Thread.parse(thread("""[""" +
            """{"id":"44444444-4444-4444-4444-444444444444","authorId":"$person","author":"Sara Hassan",""" +
            """"body":"@Bassam the contract is attached","at":"2026-12-20T07:40:00Z","mine":false,""" +
            """"mentionsMe":true,"mentions":["Bassam"],"attachments":[{"id":"$person","name":"contract.pdf",""" +
            """"kind":"file","size":20480}]},""" +
            """{"id":"55555555-5555-5555-5555-555555555555","author":"Bassam","body":null,"mine":true}""" +
            """]"""), org, room)
        assertEquals(2, parsed.messages.size)
        assertEquals("Sara Hassan", parsed.messages[0].author)
        assertTrue(parsed.messages[0].mentionsMe)
        assertEquals(listOf("Bassam"), parsed.messages[0].mentions)
        assertEquals(1, parsed.messages[0].attachments.size)
        assertFalse(parsed.messages[0].attachments[0].isImage)
        assertEquals("contract.pdf", parsed.messages[0].attachments[0].name)
        assertNull(parsed.messages[1].body)
        assertTrue(parsed.messages[1].mine)
        assertEquals("Sara Hassan", parsed.members.single().name)
    }

    @Test fun rejectsAThreadForAnotherConversation() {
        assertThrows(IllegalArgumentException::class.java) {
            Lane6Thread.parse(thread("[]"), org, "66666666-6666-6666-6666-666666666666")
        }
    }

    @Test fun aMentionIsWrittenIntoTheDraftNotAppendedTwice() {
        assertEquals("hello @Sara Hassan ", insertMention("hello @Sa", "Sara Hassan"))
        assertEquals("@Sara Hassan ", insertMention("", "Sara Hassan"))
        assertEquals(listOf("Sara Hassan"), mentionedNames("@Sara Hassan please look", listOf("Sara Hassan", "Ali")))
        assertEquals(emptyList<String>(), mentionedNames("no mentions", listOf("Sara Hassan")))
        assertEquals("Sa", mentionQuery("hello @Sa"))
        assertNull(mentionQuery("hello @Sara Hassan"))
        assertNull(mentionQuery("no at sign"))
    }

    @Test fun readsTheAdministrationPayload() {
        val admin = Lane6TeamsAdmin.parse("""{"orgId":"$org","canManage":true,""" +
            """"members":[{"id":"$person","name":"Sara Hassan","role":"hr"}],""" +
            """"channels":[{"id":"$room","name":"hr","private":true,"members":4}]}""", org)
        assertTrue(admin.canManage)
        assertEquals("hr", admin.members.single().role)
        assertTrue(admin.channels.single().isPrivate)
        assertEquals(4, admin.channels.single().members)
    }

    @Test fun readsAttachableDocuments() {
        val documents = Lane6Attachable.parse("""{"orgId":"$org","documents":[""" +
            """{"id":"$person","name":"id.pdf","kind":"file","size":1024}]}""", org)
        assertEquals("id.pdf", documents.single().name)
        assertEquals("1 KB", lane6Size(documents.single().size))
        assertEquals("1.5 MB", lane6Size(1572864))
    }
}
