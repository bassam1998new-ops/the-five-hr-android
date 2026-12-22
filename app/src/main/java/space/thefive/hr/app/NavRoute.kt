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
    data object ShellHome : NavRoute

    @Serializable
    data class Legacy(val section: String? = null) : NavRoute
}
