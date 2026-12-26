package space.thefive.hr.core.config

import kotlinx.serialization.Serializable

/**
 * Remote app configuration returned by `GET /v1/config?platform=android`.
 * Unknown fields (such as dynamic `featureFlags`) are ignored by the JSON decoder.
 */
@Serializable
data class RemoteAppConfig(
    val platform: String = "android",
    val minSupportedCode: Int = 0,
    val recommendedCode: Int = 0,
    val latestCode: Int = 0,
    val latestName: String = "0.0.0",
    val updateUrl: String = "",
    val maintenanceEnabled: Boolean = false,
    val maintenanceTitleEn: String? = null,
    val maintenanceTitleAr: String? = null,
    val maintenanceBodyEn: String? = null,
    val maintenanceBodyAr: String? = null,
)

/**
 * Gate evaluation outcome driving blocking screens and optional update banners.
 */
sealed interface AppGateDecision {
    data object Allowed : AppGateDecision

    data class Maintenance(
        val title: String,
        val body: String,
    ) : AppGateDecision

    data class ForceUpdate(
        val latestName: String,
        val updateUrl: String,
        val isStagingBuild: Boolean,
    ) : AppGateDecision

    data class RecommendedUpdate(
        val latestCode: Int,
        val latestName: String,
        val updateUrl: String,
        val isStagingBuild: Boolean,
    ) : AppGateDecision
}

/**
 * Pure gate evaluator comparing the installed integer `versionCode` against [RemoteAppConfig].
 *
 * Precedence:
 * 1. Maintenance mode (picks Arabic copy when `isArabic`, falling back to English, and vice versa).
 * 2. Forced update when `currentVersionCode < config.minSupportedCode`.
 * 3. Recommended update banner when `currentVersionCode < config.recommendedCode` and not dismissed.
 * 4. Otherwise [AppGateDecision.Allowed].
 *
 * Only `https://` update URLs are trusted; any other scheme resolves to an empty string.
 */
fun evaluateAppGate(
    currentVersionCode: Int,
    config: RemoteAppConfig,
    isArabic: Boolean,
    isStagingBuild: Boolean,
    dismissedRecommendedCode: Int? = null,
): AppGateDecision {
    if (config.maintenanceEnabled) {
        val title = pickLocalizedCopy(
            isArabic = isArabic,
            english = config.maintenanceTitleEn,
            arabic = config.maintenanceTitleAr,
        )
        val body = pickLocalizedCopy(
            isArabic = isArabic,
            english = config.maintenanceBodyEn,
            arabic = config.maintenanceBodyAr,
        )
        return AppGateDecision.Maintenance(title = title, body = body)
    }

    val safeUrl = sanitizeUpdateUrl(config.updateUrl)

    if (currentVersionCode < config.minSupportedCode) {
        return AppGateDecision.ForceUpdate(
            latestName = config.latestName,
            updateUrl = safeUrl,
            isStagingBuild = isStagingBuild,
        )
    }

    if (currentVersionCode < config.recommendedCode && dismissedRecommendedCode != config.latestCode) {
        return AppGateDecision.RecommendedUpdate(
            latestCode = config.latestCode,
            latestName = config.latestName,
            updateUrl = safeUrl,
            isStagingBuild = isStagingBuild,
        )
    }

    return AppGateDecision.Allowed
}

private fun pickLocalizedCopy(
    isArabic: Boolean,
    english: String?,
    arabic: String?,
): String {
    val primary = if (isArabic) arabic else english
    val fallback = if (isArabic) english else arabic
    return primary?.trim()?.takeIf { it.isNotEmpty() }
        ?: fallback?.trim()?.takeIf { it.isNotEmpty() }
        ?: ""
}

internal fun sanitizeUpdateUrl(raw: String): String {
    val trimmed = raw.trim()
    return if (trimmed.startsWith("https://")) trimmed else ""
}
