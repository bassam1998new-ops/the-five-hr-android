package space.thefive.hr.core.push

import space.thefive.hr.BuildConfig
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.DeletePushTokenResponse
import space.thefive.hr.core.network.RegisterPushTokenRequest
import space.thefive.hr.core.network.RegisterPushTokenResponse
import space.thefive.hr.core.settings.LocalePreferencesStore
import java.util.UUID

/**
 * Registers and removes the device FCM push token against `/v1/push/tokens`.
 * Privacy invariant: raw FCM tokens are never logged or cached in memory/disk by this class.
 */
class PushTokenRegistrar(
    private val apiClient: ApiV1Client,
    private val deviceIdStore: DeviceIdStore,
    private val localePreferences: LocalePreferencesStore,
    private val appId: String = BuildConfig.APPLICATION_ID,
    private val appVersionCode: Int = BuildConfig.VERSION_CODE,
) {
    suspend fun register(
        fcmToken: String,
        idempotencyKey: String = UUID.randomUUID().toString(),
    ): ApiResult<RegisterPushTokenResponse> {
        val normalizedToken = fcmToken.trim()
        if (normalizedToken.isEmpty()) {
            return ApiResult.Failure(
                code = "invalid_push_token",
                message = "Push token must not be blank",
                requestId = idempotencyKey,
                statusCode = 400,
            )
        }
        val deviceId = deviceIdStore.getOrCreateDeviceId()
        val locale = localePreferences.currentLanguageTag()
        return apiClient.registerPushToken(
            request = RegisterPushTokenRequest(
                deviceId = deviceId,
                platform = "android",
                appId = appId,
                fcmToken = normalizedToken,
                appVersionCode = appVersionCode,
                locale = locale,
            ),
            idempotencyKey = idempotencyKey,
        )
    }

    suspend fun unregister(): ApiResult<DeletePushTokenResponse> {
        val deviceId = deviceIdStore.getOrCreateDeviceId()
        return apiClient.deletePushToken(deviceId = deviceId)
    }
}
