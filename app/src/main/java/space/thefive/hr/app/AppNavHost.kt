package space.thefive.hr.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.feature.gate.ForceUpdateGateScreen
import space.thefive.hr.feature.gate.MaintenanceGateScreen
import space.thefive.hr.feature.shell.ShellScreen
import space.thefive.hr.feature.shell.ShellUiState

/**
 * Root Navigation 3 host backed by [rememberNavBackStack] so route state survives
 * rotation and process death. Delegates legacy rendering to [LegacyBridge].
 */
@Composable
fun AppNavHost(
    shellState: ShellUiState,
    onToggleLanguage: () -> Unit,
    onRetryStatus: () -> Unit,
    pushArea: String? = null,
    onPushConsumed: () -> Unit = {},
    initialRoute: NavRoute = NavRoute.ShellHome,
    onOpenUpdateUrl: (String) -> Unit = {},
    onDismissUpdate: (Int) -> Unit = {},
    legacyContent: @Composable (
        arabic: Boolean,
        onToggleLanguage: () -> Unit,
        initialArea: String?,
        onAreaConsumed: () -> Unit,
    ) -> Unit = { arabic, toggle, area, consumed ->
        LegacyBridge.LegacyWorkspaceScreen(
            arabic = arabic,
            onToggleLanguage = toggle,
            initialArea = area,
            onAreaConsumed = consumed,
        )
    },
) {
    when (val gate = shellState.gateDecision) {
        is AppGateDecision.Maintenance -> {
            MaintenanceGateScreen(
                title = gate.title,
                body = gate.body,
                onRetry = onRetryStatus,
                onToggleLanguage = onToggleLanguage,
            )
            return
        }
        is AppGateDecision.ForceUpdate -> {
            ForceUpdateGateScreen(
                latestName = gate.latestName,
                isStagingBuild = gate.isStagingBuild,
                onOpenUpdate = { onOpenUpdateUrl(gate.updateUrl) },
                onToggleLanguage = onToggleLanguage,
            )
            return
        }
        is AppGateDecision.RecommendedUpdate,
        AppGateDecision.Allowed,
        -> Unit
    }

    val backStack = rememberNavBackStack(initialRoute)

    // Deep-link push notification taps directly into the single Legacy(section) bridge route.
    LaunchedEffect(pushArea) {
        if (!pushArea.isNullOrBlank()) {
            val target = NavRoute.Legacy(section = pushArea)
            if (backStack.lastOrNull() != target) {
                backStack.add(target)
            }
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = {
            if (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
        },
        entryProvider = entryProvider<NavKey> {
            entry<NavRoute.ShellHome> {
                ShellScreen(
                    state = shellState,
                    onToggleLanguage = onToggleLanguage,
                    onRetryStatus = onRetryStatus,
                    onOpenLegacy = {
                        backStack.add(NavRoute.Legacy(section = null))
                    },
                    onOpenUpdateUrl = onOpenUpdateUrl,
                    onDismissUpdate = onDismissUpdate,
                )
            }
            entry<NavRoute.Legacy> { key ->
                legacyContent(
                    shellState.isArabic,
                    onToggleLanguage,
                    key.section ?: pushArea,
                    onPushConsumed,
                )
            }
        },
    )
}
