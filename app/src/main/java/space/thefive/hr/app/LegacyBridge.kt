package space.thefive.hr.app

import android.content.Context
import androidx.compose.runtime.Composable
import space.thefive.hr.core.auth.RefreshTokenStore
import space.thefive.hr.mobile.KeystoreRefreshStore
import space.thefive.hr.mobile.MobileEntry
import space.thefive.hr.mobile.MobilePush

/**
 * THE SINGLE legacy bridge file in `app/`, `core/`, and `feature/` permitted by
 * `scripts/check-architecture.py` to import `space.thefive.hr.mobile.*`.
 *
 * Every legacy dependency required by the shell or startup wiring passes through here
 * until the corresponding `feature/*` slice replaces and deletes the legacy code.
 */
internal object LegacyBridge {
    const val EXTRA_PUSH_AREA: String = MobilePush.EXTRA_AREA

    fun createKeystoreRefreshStore(context: Context): RefreshTokenStore =
        KeystoreRefreshStore(context.applicationContext)

    @Composable
    fun LegacyWorkspaceScreen(
        arabic: Boolean,
        onToggleLanguage: () -> Unit,
        initialArea: String?,
        onAreaConsumed: () -> Unit,
    ) {
        MobileEntry(
            arabic = arabic,
            onLanguage = onToggleLanguage,
            initialArea = initialArea,
            onAreaConsumed = onAreaConsumed,
        )
    }
}
