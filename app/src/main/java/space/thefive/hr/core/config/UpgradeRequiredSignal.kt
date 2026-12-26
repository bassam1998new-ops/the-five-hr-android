package space.thefive.hr.core.config

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide reactive signal raised whenever any `/v1` API response returns HTTP 426
 * (`Upgrade Required`), allowing [space.thefive.hr.feature.shell.ShellViewModel] to enforce
 * the blocking force-update gate immediately mid-session.
 */
class UpgradeRequiredSignal {
    private val _required = MutableStateFlow(false)
    val required: StateFlow<Boolean> = _required.asStateFlow()

    fun markUpgradeRequired() {
        _required.value = true
    }

    fun clear() {
        _required.value = false
    }
}
