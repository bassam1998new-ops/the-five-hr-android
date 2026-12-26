package space.thefive.hr.core.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import space.thefive.hr.core.config.AppGateDecision

class PlayInAppUpdaterTest {

    @Test
    fun selectsImmediateAndFlexibleForProductionAndDirectDownloadForStaging() {
        val forceUpdate = AppGateDecision.ForceUpdate(
            latestName = "2.0.0",
            updateUrl = "https://play.google.com/store/apps/details?id=space.thefive.hr",
            isStagingBuild = false,
        )
        val recommendedUpdate = AppGateDecision.RecommendedUpdate(
            latestCode = 42,
            latestName = "1.5.0",
            updateUrl = "https://play.google.com/store/apps/details?id=space.thefive.hr",
            isStagingBuild = false,
        )

        assertEquals(
            UpdateFlowKind.Immediate,
            selectUpdateFlowKind(decision = forceUpdate, isStagingBuild = false),
        )
        assertEquals(
            UpdateFlowKind.Flexible,
            selectUpdateFlowKind(decision = recommendedUpdate, isStagingBuild = false),
        )
        assertEquals(
            UpdateFlowKind.DirectDownload,
            selectUpdateFlowKind(decision = forceUpdate.copy(isStagingBuild = true), isStagingBuild = true),
        )
        assertEquals(
            UpdateFlowKind.DirectDownload,
            selectUpdateFlowKind(decision = recommendedUpdate.copy(isStagingBuild = true), isStagingBuild = true),
        )
        assertNull(selectUpdateFlowKind(decision = AppGateDecision.Allowed, isStagingBuild = false))
        assertNull(
            selectUpdateFlowKind(
                decision = AppGateDecision.Maintenance(title = "Maintenance", body = "Soon"),
                isStagingBuild = false,
            ),
        )
    }
}
