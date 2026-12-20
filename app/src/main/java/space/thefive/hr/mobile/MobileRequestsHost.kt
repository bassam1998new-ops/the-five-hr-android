package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember

/* THE REQUESTS LANE'S OWN ROUTES.
 *
 * These screens hang behind their own routes so the integrator can wire them into the navigation
 * graph without this lane touching it: one entry point, `MobileRequestsHost`, takes the route to
 * open and the way back, and the lane keeps its own small stack in between. A notification's deep
 * link is a `Queue(focus = "leave:<id>")`, which is the same key the queue's rows carry.
 */
internal sealed interface RequestsRoute {
    /** The unified queue. `focus` opens one record the way a notification's link does. */
    data class Queue(val focus: String? = null) : RequestsRoute
    data class Leave(val id: String) : RequestsRoute
    data object LeaveHistory : RequestsRoute
    data class Payroll(val id: String) : RequestsRoute
    /** The attendance requests; `focus` opens that one request's own card. */
    data class Attendance(val focus: String? = null) : RequestsRoute
    /** Dina's approvals, with the three decisions on them. */
    data object Approvals : RequestsRoute
    data class Approval(val id: String) : RequestsRoute
}

/**
 * The lane's one entry point.
 *
 * @param onBack the host's way out of the lane (the integrator returns to Home).
 * @param onSessionRejected a 401 anywhere in the lane: the integrator signs the person out.
 */
@Composable
internal fun MobileRequestsHost(session: MobileSession, workspace: String, userId: String,
    start: RequestsRoute = RequestsRoute.Queue(), onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    val stack = remember(start) { mutableStateListOf(start) }
    fun push(route: RequestsRoute) { stack.add(route) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else onBack() }
    BackHandler { pop() }
    when (val current = stack.last()) {
        is RequestsRoute.Queue -> MobileRequestsQueue(session, workspace, userId, current.focus,
            onBack = { pop() }, onOpen = { push(it) }, onSessionRejected = onSessionRejected)
        is RequestsRoute.Leave -> MobileLeaveRequest(session, workspace, current.id,
            onBack = { pop() }, onSessionRejected = onSessionRejected)
        RequestsRoute.LeaveHistory -> MobileLeaveHistory(session, workspace,
            onBack = { pop() }, onOpen = { push(RequestsRoute.Leave(it)) },
            onSessionRejected = onSessionRejected)
        is RequestsRoute.Payroll -> MobilePayrollRequest(session, workspace, current.id,
            onBack = { pop() }, onSessionRejected = onSessionRejected)
        is RequestsRoute.Attendance -> MobileAttendanceRequests(session, workspace, current.focus,
            onBack = { pop() }, onSessionRejected = onSessionRejected)
        RequestsRoute.Approvals -> MobileDinaApprovals(session, workspace, userId,
            onBack = { pop() }, onOpen = { push(RequestsRoute.Approval(it)) },
            onSessionRejected = onSessionRejected)
        is RequestsRoute.Approval -> MobileDinaApproval(session, workspace, userId, current.id,
            onBack = { pop() }, onDecided = { pop() }, onSessionRejected = onSessionRejected)
    }
}
