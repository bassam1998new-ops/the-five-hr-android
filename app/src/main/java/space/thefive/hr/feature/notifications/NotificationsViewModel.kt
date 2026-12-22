package space.thefive.hr.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.NotificationItem
import space.thefive.hr.core.push.DeepLinkRouter
import space.thefive.hr.core.push.PushTarget
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.UUID

enum class NotificationsFilter(val queryValue: String) {
    ALL("all"),
    UNREAD("unread"),
}

data class NotificationsUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val filter: NotificationsFilter = NotificationsFilter.ALL,
    val items: List<NotificationItem> = emptyList(),
    val unreadCount: Int = 0,
    val errorMessage: String? = null,
    val pendingTarget: PushTarget? = null,
)

class NotificationsViewModel(
    private val apiClient: ApiV1Client,
    private val undoController: UndoController? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    fun loadNotifications(filter: NotificationsFilter = _uiState.value.filter) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, filter = filter, errorMessage = null) }
            when (val result = apiClient.fetchNotifications(filter = filter.queryValue)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            filter = filter,
                            items = result.data.items,
                            unreadCount = result.data.unreadCount,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            filter = filter,
                            errorMessage = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            filter = filter,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun selectFilter(filter: NotificationsFilter) {
        if (_uiState.value.filter == filter && !_uiState.value.isLoading && _uiState.value.errorMessage == null) {
            return
        }
        loadNotifications(filter)
    }

    fun onNotificationClicked(
        item: NotificationItem,
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val target = DeepLinkRouter.route(
            id = item.targetId ?: item.id,
            type = item.targetSection ?: item.type,
        )
        if (!item.isUnread) {
            _uiState.update { it.copy(pendingTarget = target) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val result = apiClient.markNotificationRead(id = item.id, idempotencyKey = idempotencyKey)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        val updatedItems = if (state.filter == NotificationsFilter.UNREAD) {
                            state.items.filterNot { it.id == item.id }
                        } else {
                            state.items.map { entry ->
                                if (entry.id == item.id && entry.readAt.isNullOrBlank()) {
                                    entry.copy(readAt = "read")
                                } else {
                                    entry
                                }
                            }
                        }
                        val nextUnread = result.data.unreadCount.coerceAtLeast(0)
                        state.copy(
                            isBusy = false,
                            items = updatedItems,
                            unreadCount = nextUnread,
                            pendingTarget = target,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = result.message)
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun markAllRead(
        toastMessage: String = "All notifications marked as read",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val snapshotItems = _uiState.value.items
        val snapshotUnread = _uiState.value.unreadCount
        if (snapshotUnread <= 0 && snapshotItems.none { it.isUnread }) return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val result = apiClient.markAllNotificationsRead(idempotencyKey = idempotencyKey)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        val updatedItems = if (state.filter == NotificationsFilter.UNREAD) {
                            emptyList()
                        } else {
                            state.items.map { entry ->
                                if (entry.readAt.isNullOrBlank()) entry.copy(readAt = "read") else entry
                            }
                        }
                        state.copy(
                            isBusy = false,
                            items = updatedItems,
                            unreadCount = result.data.unreadCount.coerceAtLeast(0),
                        )
                    }
                    undoController?.show(
                        message = toastMessage,
                        undoClass = UndoClass.SERVER_COMPENSATING,
                        onUndo = {
                            _uiState.update { state ->
                                state.copy(
                                    items = snapshotItems,
                                    unreadCount = snapshotUnread,
                                )
                            }
                            loadNotifications(_uiState.value.filter)
                        },
                    )
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = result.message)
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun consumeTarget() {
        _uiState.update { it.copy(pendingTarget = null) }
    }
}
