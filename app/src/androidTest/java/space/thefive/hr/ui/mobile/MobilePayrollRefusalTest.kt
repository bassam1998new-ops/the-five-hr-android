package space.thefive.hr.ui.mobile

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.R
import space.thefive.hr.mobile.PayrollBytes
import space.thefive.hr.mobile.PayrollGateway
import space.thefive.hr.mobile.PayrollHttp
import space.thefive.hr.mobile.MobilePayrollRun
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.setReadyContent
import space.thefive.hr.ui.testText

/**
 * The one that matters if it is wrong: a money action on a locked session must read as refused,
 * not as done. The server answers 200 with the reason in the body, so a screen that reads the
 * status alone would say the action succeeded while nothing moved.
 */
class MobilePayrollRefusalTest {
    @get:Rule val compose = createComposeRule()
    private val org = "11111111-2222-4333-8444-555555555555"
    private val runId = "22222222-2222-4333-8444-555555555555"
    private val unlock = "Unlock your session and try again."

    private fun runJson(status: String) =
        """{"orgId":"$org","currency":"EGP","checked":true,"canProceed":false,"complete":false,""" +
            """"current":"earnings","canManage":true,"steps":[{"key":"employees","state":"done"},""" +
            """{"key":"earnings","state":"current"}],""" +
            """"blocks":[{"id":"attendance_missing","step":"earnings","severity":"blocker",""" +
            """"title":"Attendance missing","description":"Two days are unrecorded","fix":"attendance",""" +
            """"affectedEmployeeIds":["e1"],"requiresAcknowledgement":false}],""" +
            """"run":{"id":"$runId","companyName":"Acme","period":"2026-12","status":"$status",""" +
            """"itemCount":2,"headcount":2,"gross":20000,"net":17000,"employerCost":23000,""" +
            """"currency":"EGP","paidAt":null},""" +
            """"items":[{"id":"item-1","employeeId":"e1","name":"Mona","net":9000,"delivery":"sent"},""" +
            """{"id":"item-2","employeeId":"e2","name":"Ali","net":8000,"delivery":"failed"}]}"""

    /** A run that has left draft with a check whose fix changes its inputs: the screen offers Reopen. */
    private fun gateway(): PayrollGateway = object : PayrollGateway {
        override suspend fun home() = PayrollHttp(503, "")
        override suspend fun run(runId: String) = PayrollHttp(200, runJson("reviewed"))
        override suspend fun history(page: Int) = PayrollHttp(503, "")
        override suspend fun employees(page: Int) = PayrollHttp(503, "")
        override suspend fun employee(id: String) = PayrollHttp(503, "")
        override suspend fun release(runId: String) = PayrollHttp(503, "")
        override suspend fun settings() = PayrollHttp(503, "")
        override suspend fun saveSettings(body: String, idempotencyKey: String) = PayrollHttp(503, "")
        override suspend fun payslips(runId: String?) = PayrollHttp(503, "")
        override suspend fun resendPayslip(itemId: String, email: String, idempotencyKey: String) = PayrollHttp(503, "")
        override suspend fun act(runId: String, action: String, body: String, idempotencyKey: String) =
            PayrollHttp(200, """{"ok":false,"error":"$unlock"}""")
        override suspend fun export(kind: String, runId: String) = PayrollBytes(503, ByteArray(0))
    }

    @Test fun aLockedSessionIsToldTheReopenWasRefused() {
        compose.setReadyContent {
            TestLocaleTheme {
                MobilePayrollRun(gateway(), org, runId, onChanged = {}, onOpenPayslips = {},
                    onBack = {}, onSessionRejected = {})
            }
        }
        compose.onNodeWithTag("payroll-action-reopen").performScrollTo().performClick()
        // The confirmation dialog repeats the action's own word; take the one in the dialog.
        val label = testText(R.string.payroll_lane_action_reopen)
        val buttons = compose.onAllNodesWithText(label)
        buttons[buttons.fetchSemanticsNodes().lastIndex].performClick()
        compose.onNodeWithText(unlock).assertExists()
        compose.onNodeWithText(testText(R.string.payroll_lane_action_done)).assertDoesNotExist()
    }
}
