package space.thefive.hr.mobile

import org.junit.Assert.*
import org.junit.Test

class MobilePayrollModelsTest {
    private val org = "org-1"

    @Test fun listsPaidMonthsNewestFirst() {
        val body = """{"orgId":"$org","paid":[""" +
            """{"period":"2026-11","net":12500,"currency":"EGP","paidAt":"2026-11-30"},""" +
            """{"period":"2026-10","net":12000.5,"currency":"EGP","paidAt":null}],""" +
            """"preparing":{"period":"2026-12"},"payDay":30}"""
        val list = PayslipList.parse(body, org)
        assertEquals(listOf("2026-11", "2026-10"), list.paid.map { it.period })
        assertEquals(12500.0, list.paid[0].net, 0.001)
        assertNull(list.paid[1].paidAt)
        assertEquals("2026-12", list.preparing)
        assertEquals(30, list.payDay)
    }

    @Test fun rejectsAnotherWorkspaceAndWrongOrder() {
        assertThrows(IllegalArgumentException::class.java) {
            PayslipList.parse("""{"orgId":"other","paid":[],"preparing":null,"payDay":null}""", org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PayslipList.parse("""{"orgId":"$org","paid":[{"period":"2026-10","net":1,"currency":"EGP","paidAt":null},""" +
                """{"period":"2026-11","net":1,"currency":"EGP","paidAt":null}],"preparing":null,"payDay":null}""", org)
        }
    }

    @Test fun detailKeepsOnlyWhatTheServerSent() {
        val body = """{"orgId":"$org","period":"2026-11","employeeName":"Employee","net":12500,"currency":"EGP",""" +
            """"paidAt":"2026-11-30","issuer":"The Five HR","paymentMethod":"bank",""" +
            """"breakdown":[{"label":"Basic","amount":10000},{"label":"Tax","amount":-500}]}"""
        val detail = PayslipDetail.parse(body, org, "2026-11")
        assertEquals(12500.0, detail.net, 0.001)
        assertEquals("The Five HR", detail.issuer)
        assertEquals(listOf(PayslipLine("Basic", "10000", null), PayslipLine("Tax", "-500", null)), detail.lines)
        assertThrows(IllegalArgumentException::class.java) {
            PayslipDetail.parse(body, org, "2026-10")
        }
    }

    @Test fun amountsAreGroupedWithoutFakePrecision() {
        assertEquals("12,500", money(12500.0))
        assertEquals("12,000.50", money(12000.5))
        assertEquals("1,234,567.89", money(1234567.89))
        assertEquals("0", money(0.0))
    }

    @Test fun monthLabelIsTheStoredPeriod() {
        assertEquals("November 2026", payslipMonthLabel("2026-11"))
        assertEquals("January 2026", payslipMonthLabel("2026-01"))
    }
}
