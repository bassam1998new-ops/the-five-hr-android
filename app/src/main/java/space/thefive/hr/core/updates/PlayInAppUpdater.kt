package space.thefive.hr.core.updates

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.core.config.sanitizeUpdateUrl

/**
 * Update delivery strategy derived from the active [AppGateDecision] and build flavor.
 */
enum class UpdateFlowKind {
    Immediate,
    Flexible,
    DirectDownload,
}

/**
 * Pure selector deciding whether an update uses Google Play Immediate/Flexible flows
 * (production) or a direct HTTPS APK download link (staging).
 */
fun selectUpdateFlowKind(
    decision: AppGateDecision,
    isStagingBuild: Boolean,
): UpdateFlowKind? = when (decision) {
    is AppGateDecision.ForceUpdate ->
        if (isStagingBuild) UpdateFlowKind.DirectDownload else UpdateFlowKind.Immediate
    is AppGateDecision.RecommendedUpdate ->
        if (isStagingBuild) UpdateFlowKind.DirectDownload else UpdateFlowKind.Flexible
    AppGateDecision.Allowed,
    is AppGateDecision.Maintenance,
    -> null
}

/**
 * Coordinates Google Play In-App Updates (Immediate / Flexible) on production builds and
 * falls back gracefully to sanitized `https://` update URLs (or Play Store listing) on
 * sideloaded devices or staging builds.
 */
class PlayInAppUpdateCoordinator(
    private val activity: ComponentActivity,
    private val appUpdateManagerFactory: (ComponentActivity) -> AppUpdateManager = {
        AppUpdateManagerFactory.create(it)
    },
) : DefaultLifecycleObserver {

    private var activeFlowKind: UpdateFlowKind? = null
    private var listenerRegistered = false

    private val appUpdateManager: AppUpdateManager by lazy {
        appUpdateManagerFactory(activity)
    }

    private val updateLauncher = activity.registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { _ ->
        // Result handled via InstallStateUpdatedListener or Play's immediate blocking UI.
    }

    private val installStateListener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) {
            runCatching { appUpdateManager.completeUpdate() }
        }
    }

    init {
        activity.lifecycle.addObserver(this)
    }

    fun launchUpdate(decision: AppGateDecision, isStagingBuild: Boolean) {
        val kind = selectUpdateFlowKind(decision, isStagingBuild) ?: return
        activeFlowKind = kind

        val fallbackUrl = when (decision) {
            is AppGateDecision.ForceUpdate -> decision.updateUrl
            is AppGateDecision.RecommendedUpdate -> decision.updateUrl
            else -> ""
        }

        when (kind) {
            UpdateFlowKind.DirectDownload -> {
                openFallbackUrl(fallbackUrl, includePlayStoreFallback = false)
            }
            UpdateFlowKind.Immediate -> {
                startPlayInAppUpdate(
                    appUpdateType = AppUpdateType.IMMEDIATE,
                    fallbackUrl = fallbackUrl,
                )
            }
            UpdateFlowKind.Flexible -> {
                startPlayInAppUpdate(
                    appUpdateType = AppUpdateType.FLEXIBLE,
                    fallbackUrl = fallbackUrl,
                )
            }
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        val kind = activeFlowKind ?: return
        if (kind == UpdateFlowKind.DirectDownload) return

        runCatching {
            appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
                if (kind == UpdateFlowKind.Immediate &&
                    info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                ) {
                    runCatching {
                        appUpdateManager.startUpdateFlowForResult(
                            info,
                            updateLauncher,
                            AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build(),
                        )
                    }
                } else if (kind == UpdateFlowKind.Flexible &&
                    info.installStatus() == InstallStatus.DOWNLOADED
                ) {
                    runCatching { appUpdateManager.completeUpdate() }
                }
            }
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        if (listenerRegistered) {
            runCatching { appUpdateManager.unregisterListener(installStateListener) }
            listenerRegistered = false
        }
        activity.lifecycle.removeObserver(this)
    }

    private fun startPlayInAppUpdate(
        appUpdateType: Int,
        fallbackUrl: String,
    ) {
        val startedQuery = runCatching {
            appUpdateManager.appUpdateInfo
                .addOnSuccessListener { info ->
                    val isUpdateAvailable =
                        info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE ||
                            (appUpdateType == AppUpdateType.IMMEDIATE &&
                                info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS)
                    if (isUpdateAvailable && info.isUpdateTypeAllowed(appUpdateType)) {
                        if (appUpdateType == AppUpdateType.FLEXIBLE && !listenerRegistered) {
                            runCatching {
                                appUpdateManager.registerListener(installStateListener)
                                listenerRegistered = true
                            }
                        }
                        val started = runCatching {
                            appUpdateManager.startUpdateFlowForResult(
                                info,
                                updateLauncher,
                                AppUpdateOptions.newBuilder(appUpdateType).build(),
                            )
                        }.getOrDefault(false)
                        if (!started) {
                            openFallbackUrl(fallbackUrl, includePlayStoreFallback = true)
                        }
                    } else {
                        openFallbackUrl(fallbackUrl, includePlayStoreFallback = true)
                    }
                }
                .addOnFailureListener {
                    openFallbackUrl(fallbackUrl, includePlayStoreFallback = true)
                }
        }.isSuccess

        if (!startedQuery) {
            openFallbackUrl(fallbackUrl, includePlayStoreFallback = true)
        }
    }

    private fun openFallbackUrl(rawUrl: String, includePlayStoreFallback: Boolean) {
        val sanitized = sanitizeUpdateUrl(rawUrl)
        val targetUrl = sanitized.ifEmpty {
            if (includePlayStoreFallback) {
                "https://play.google.com/store/apps/details?id=${activity.packageName}"
            } else {
                ""
            }
        }
        if (targetUrl.isEmpty()) return
        runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
        }
    }
}
