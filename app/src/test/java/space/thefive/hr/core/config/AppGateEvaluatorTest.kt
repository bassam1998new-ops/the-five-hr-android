package space.thefive.hr.core.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppGateEvaluatorTest {

    private val baseConfig = RemoteAppConfig(
        platform = "android",
        minSupportedCode = 10,
        recommendedCode = 20,
        latestCode = 25,
        latestName = "1.2.5",
        updateUrl = "https://play.google.com/store/apps/details?id=space.thefive.hr",
        maintenanceEnabled = false,
        maintenanceTitleEn = "Scheduled downtime",
        maintenanceTitleAr = "توقف مجدول",
        maintenanceBodyEn = "Back soon.",
        maintenanceBodyAr = "سنعود قريباً.",
    )

    @Test
    fun maintenanceTakesPriorityOverForceUpdateAndSelectsLanguageWithFallback() {
        val maintenance = baseConfig.copy(maintenanceEnabled = true)

        val enDecision = evaluateAppGate(
            currentVersionCode = 1,
            config = maintenance,
            isArabic = false,
            isStagingBuild = false,
        )
        assertEquals(
            AppGateDecision.Maintenance(title = "Scheduled downtime", body = "Back soon."),
            enDecision,
        )

        val arDecision = evaluateAppGate(
            currentVersionCode = 1,
            config = maintenance,
            isArabic = true,
            isStagingBuild = false,
        )
        assertEquals(
            AppGateDecision.Maintenance(title = "توقف مجدول", body = "سنعود قريباً."),
            arDecision,
        )

        val fallbackToEn = evaluateAppGate(
            currentVersionCode = 1,
            config = maintenance.copy(maintenanceTitleAr = "  ", maintenanceBodyAr = null),
            isArabic = true,
            isStagingBuild = false,
        )
        assertEquals(
            AppGateDecision.Maintenance(title = "Scheduled downtime", body = "Back soon."),
            fallbackToEn,
        )

        val fallbackToAr = evaluateAppGate(
            currentVersionCode = 1,
            config = maintenance.copy(maintenanceTitleEn = "", maintenanceBodyEn = " "),
            isArabic = false,
            isStagingBuild = false,
        )
        assertEquals(
            AppGateDecision.Maintenance(title = "توقف مجدول", body = "سنعود قريباً."),
            fallbackToAr,
        )
    }

    @Test
    fun forceUpdateTriggersOnlyBelowMinSupportedIntegerCode() {
        val belowMin = evaluateAppGate(
            currentVersionCode = 9,
            config = baseConfig,
            isArabic = false,
            isStagingBuild = true,
        )
        assertEquals(
            AppGateDecision.ForceUpdate(
                latestName = "1.2.5",
                updateUrl = "https://play.google.com/store/apps/details?id=space.thefive.hr",
                isStagingBuild = true,
            ),
            belowMin,
        )

        val equalMin = evaluateAppGate(
            currentVersionCode = 10,
            config = baseConfig,
            isArabic = false,
            isStagingBuild = true,
        )
        assertTrue(equalMin is AppGateDecision.RecommendedUpdate)
    }

    @Test
    fun recommendedUpdateRespectsIntegerBoundaryAndDismissal() {
        val belowRecommended = evaluateAppGate(
            currentVersionCode = 19,
            config = baseConfig,
            isArabic = false,
            isStagingBuild = false,
            dismissedRecommendedCode = 24,
        )
        assertEquals(
            AppGateDecision.RecommendedUpdate(
                latestCode = 25,
                latestName = "1.2.5",
                updateUrl = "https://play.google.com/store/apps/details?id=space.thefive.hr",
                isStagingBuild = false,
            ),
            belowRecommended,
        )

        val dismissed = evaluateAppGate(
            currentVersionCode = 19,
            config = baseConfig,
            isArabic = false,
            isStagingBuild = false,
            dismissedRecommendedCode = 25,
        )
        assertEquals(AppGateDecision.Allowed, dismissed)

        val atRecommended = evaluateAppGate(
            currentVersionCode = 20,
            config = baseConfig,
            isArabic = false,
            isStagingBuild = false,
        )
        assertEquals(AppGateDecision.Allowed, atRecommended)
    }

    @Test
    fun untrustedUpdateUrlIsSanitizedToEmptyString() {
        val httpConfig = baseConfig.copy(updateUrl = "http://insecure.example.com/app.apk")
        val force = evaluateAppGate(
            currentVersionCode = 5,
            config = httpConfig,
            isArabic = false,
            isStagingBuild = true,
        ) as AppGateDecision.ForceUpdate
        assertEquals("", force.updateUrl)

        val intentConfig = baseConfig.copy(updateUrl = "javascript:alert(1)")
        val recommended = evaluateAppGate(
            currentVersionCode = 15,
            config = intentConfig,
            isArabic = false,
            isStagingBuild = false,
        ) as AppGateDecision.RecommendedUpdate
        assertEquals("", recommended.updateUrl)
    }
}
