package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NotificationItem(
    val id: String,
    val type: String = "notification",
    val title: String = "",
    val body: String = "",
    @SerialName("readAt")
    @JsonNames("read_at")
    val readAt: String? = null,
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String? = null,
    @SerialName("targetId")
    @JsonNames("target_id")
    val targetId: String? = null,
    @SerialName("targetSection")
    @JsonNames("target_section")
    val targetSection: String? = null,
) {
    val isUnread: Boolean
        get() = readAt.isNullOrBlank()
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NotificationsResponse(
    val items: List<NotificationItem> = emptyList(),
    @SerialName("unreadCount")
    @JsonNames("unread_count")
    val unreadCount: Int = 0,
)

@Serializable
data class MarkNotificationReadRequest(
    val id: String? = null,
    val all: Boolean? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class MarkNotificationReadResponse(
    @SerialName("updatedCount")
    @JsonNames("updated_count")
    val updatedCount: Int = 0,
    @SerialName("unreadCount")
    @JsonNames("unread_count")
    val unreadCount: Int = 0,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RegisterPushTokenRequest(
    @SerialName("deviceId")
    @JsonNames("device_id")
    val deviceId: String,
    val platform: String = "android",
    @SerialName("appId")
    @JsonNames("app_id")
    val appId: String,
    @SerialName("fcmToken")
    @JsonNames("fcm_token")
    val fcmToken: String,
    @SerialName("appVersionCode")
    @JsonNames("app_version_code")
    val appVersionCode: Int,
    val locale: String,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RegisterPushTokenResponse(
    val registered: Boolean = false,
    @SerialName("deviceId")
    @JsonNames("device_id")
    val deviceId: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DeletePushTokenResponse(
    val removed: Boolean = false,
    @SerialName("deviceId")
    @JsonNames("device_id")
    val deviceId: String? = null,
)
