package space.thefive.hr.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Type-safe Navigation 3 routes for the clean Android shell.
 * All routes are `@Serializable` so `rememberNavBackStack` survives rotation and process death.
 */
@Serializable
sealed interface NavRoute : NavKey {
    @Serializable
    data object Launch : NavRoute

    @Serializable
    data object ShellHome : NavRoute

    @Serializable
    data object SignIn : NavRoute

    @Serializable
    data object SignUp : NavRoute

    @Serializable
    data object MfaChallenge : NavRoute

    @Serializable
    data object TermsAccept : NavRoute

    @Serializable
    data object AccountDeletion : NavRoute

    @Serializable
    data object Home : NavRoute

    @Serializable
    data object MoreHub : NavRoute

    @Serializable
    data object ProfileHub : NavRoute

    @Serializable
    data object PinSecurity : NavRoute

    @Serializable
    data object Profile : NavRoute

    @Serializable
    data object Sessions : NavRoute

    @Serializable
    data object Notifications : NavRoute

    @Serializable
    data object Attendance : NavRoute

    @Serializable
    data object Leave : NavRoute

    @Serializable
    data object Payslips : NavRoute

    @Serializable
    data object PayrollHub : NavRoute

    @Serializable
    data object People : NavRoute

    @Serializable
    data object Documents : NavRoute

    @Serializable
    data object Approvals : NavRoute

    @Serializable
    data object Dina : NavRoute

    @Serializable
    data object Hiring : NavRoute

    @Serializable
    data object Company : NavRoute

    @Serializable
    data object Billing : NavRoute

    @Serializable
    data object SalaryCalculator : NavRoute
}
