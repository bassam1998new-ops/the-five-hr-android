package space.thefive.hr.core.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import space.thefive.hr.R

class PushPayloadParserTest {

    @Test
    fun extractsOnlyIdAndTypeAndDropsAllPiiFields() {
        val payload = PushPayloadParser.parse(
            mapOf(
                "id" to "  notif-123  ",
                "type" to "  leave ",
                "employee_name" to "Nadia Hassan",
                "salary" to "25000 EGP",
                "reason" to "Medical leave details",
                "body" to "Private body text",
                "title" to "Private title",
                "national_id" to "29901011234567",
            ),
        )

        assertEquals(PushPayload(id = "notif-123", type = "leave"), payload)
        assertEquals("notif-123", payload.id)
        assertEquals("leave", payload.type)
    }

    @Test
    fun blankIdOrTypeNormalizesToNull() {
        val payload = PushPayloadParser.parse(
            mapOf(
                "id" to "   ",
                "type" to "",
                "employee_name" to "Secret Name",
            ),
        )

        assertNull(payload.id)
        assertNull(payload.type)
    }

    @Test
    fun mapsTypesToPrivacySafeChannelsAndGenericBodyStrings() {
        assertEquals(
            PushPayloadParser.CHANNEL_APPROVALS to R.string.push_body_leave,
            PushPayloadParser.channelAndBodyRes("leave"),
        )
        assertEquals(
            PushPayloadParser.CHANNEL_APPROVALS to R.string.push_body_approvals,
            PushPayloadParser.channelAndBodyRes("approval"),
        )
        assertEquals(
            PushPayloadParser.CHANNEL_PAYROLL to R.string.push_body_payroll,
            PushPayloadParser.channelAndBodyRes("payslips"),
        )
        assertEquals(
            PushPayloadParser.CHANNEL_DOCUMENTS to R.string.push_body_documents,
            PushPayloadParser.channelAndBodyRes("documents"),
        )
        assertEquals(
            PushPayloadParser.CHANNEL_ATTENDANCE to R.string.push_body_attendance,
            PushPayloadParser.channelAndBodyRes("attendance"),
        )
        assertEquals(
            PushPayloadParser.CHANNEL_GENERAL to R.string.push_default_body,
            PushPayloadParser.channelAndBodyRes("unknown"),
        )
    }
}
