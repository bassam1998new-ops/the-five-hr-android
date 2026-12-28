package space.thefive.hr.feature.payroll

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.CreateAccessRequestBody
import space.thefive.hr.core.network.CreatePayslipProblemRequest
import space.thefive.hr.core.network.PayslipDetailResponse
import space.thefive.hr.core.network.PayslipItem
import space.thefive.hr.core.network.isSafePdfUrl
import java.util.Calendar
import java.util.UUID

/**
 * Immutable UI state for the Slice 5A My Payslips screen.
 * Holds year filter, payslip summaries, detail breakdown, short-lived PDF launch state,
 * and shared access-request handling on 403 no-linked-employee responses.
 */
data class PayslipsUiState(
    val isLoading: Boolean = true,
    val isDetailLoading: Boolean = false,
    val isPdfLoading: Boolean = false,
    val errorMessage: String? = null,
    val selectedYear: Int = DEFAULT_YEAR,
    val availableYears: List<Int> = listOf(DEFAULT_YEAR, DEFAULT_YEAR - 1, DEFAULT_YEAR - 2),
    val payslips: List<PayslipItem> = emptyList(),
    val selectedPayslip: PayslipDetailResponse? = null,
    val showDetailDialog: Boolean = false,
    val detailError: String? = null,
    val pdfError: String? = null,
    val pendingPdfUrl: String? = null,
    val accessDenied: Boolean = false,
    val showRequestAccessDialog: Boolean = false,
    val grantorCount: Int = 0,
    val accessRequestPending: Boolean = false,
    val isSubmittingAccessRequest: Boolean = false,
    val hideAmounts: Boolean = false,
    val showAskAboutPayDialog: Boolean = false,
    val isSubmittingPayQuestion: Boolean = false,
    val payQuestionSent: Boolean = false,
    val payQuestionError: String? = null,
) {
    companion object {
        val DEFAULT_YEAR: Int = Calendar.getInstance().get(Calendar.YEAR)
        const val PDF_NOT_AVAILABLE = "pdf_not_available"
        const val PDF_INVALID_URL = "pdf_invalid_url"
    }
}

/**
 * State holder for Slice 5A My Payslips:
 * loads employee payslips by year, fetches earnings and deductions breakdown,
 * requests short-lived signed PDF URLs without local caching, and handles 403
 * no-linked-employee responses via the shared access-request dialog.
 */
class PayslipsViewModel(
    private val apiClient: ApiV1Client,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PayslipsUiState())
    val uiState: StateFlow<PayslipsUiState> = _uiState.asStateFlow()

    /** Loads the authenticated employee's payslips for [year]. */
    fun loadPayslips(year: Int = _uiState.value.selectedYear) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    selectedYear = year,
                    errorMessage = null,
                )
            }
            when (val result = apiClient.fetchMyPayslips(year = year)) {
                is ApiResult.Success -> {
                    val data = result.data
                    val resolvedYears = if (data.years.isNotEmpty()) {
                        data.years.distinct().sortedDescending()
                    } else {
                        _uiState.value.availableYears
                    }
                    val denied = data.accessDenied == true
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            selectedYear = data.year ?: year,
                            availableYears = resolvedYears,
                            payslips = if (denied) emptyList() else data.items,
                            accessDenied = denied,
                            grantorCount = data.grantorCount ?: state.grantorCount,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == 403) {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                payslips = emptyList(),
                                accessDenied = true,
                                showRequestAccessDialog = true,
                                errorMessage = null,
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                errorMessage = result.message,
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Switches the active year filter and reloads payslips from the server. */
    fun selectYear(year: Int) {
        if (year == _uiState.value.selectedYear && !_uiState.value.isLoading && _uiState.value.errorMessage == null) {
            return
        }
        loadPayslips(year = year)
    }

    /** Opens the detail dialog and loads full earnings/deductions breakdown for [item]. */
    fun openPayslipDetail(item: PayslipItem) {
        _uiState.update {
            it.copy(
                showDetailDialog = true,
                isDetailLoading = true,
                detailError = null,
                pdfError = null,
                pendingPdfUrl = null,
                selectedPayslip = PayslipDetailResponse(
                    id = item.id,
                    period = item.period,
                    currency = item.currency,
                    grossMinor = item.grossMinor,
                    deductionsMinor = item.deductionsMinor,
                    netMinor = item.netMinor,
                    status = item.status,
                    paidAt = item.paidAt,
                    hasPdf = item.hasPdf,
                    notes = item.notes,
                ),
            )
        }
        viewModelScope.launch {
            when (val result = apiClient.fetchMyPayslipDetail(item.id)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isDetailLoading = false,
                            selectedPayslip = result.data,
                            detailError = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            isDetailLoading = false,
                            detailError = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isDetailLoading = false,
                            detailError = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Closes the payslip detail dialog and clears transient PDF state. */
    fun dismissPayslipDetail() {
        _uiState.update {
            it.copy(
                showDetailDialog = false,
                isDetailLoading = false,
                isPdfLoading = false,
                selectedPayslip = null,
                detailError = null,
                pdfError = null,
                pendingPdfUrl = null,
            )
        }
    }

    /**
     * Fetches a short-lived signed URL for the selected payslip's PDF and emits it via
     * [PayslipsUiState.pendingPdfUrl] for immediate external viewer handoff.
     * Never writes PDF bytes to disk or shared storage.
     */
    fun requestPdfUrl(payslipId: String) {
        val current = _uiState.value
        if (current.isPdfLoading) return
        val detail = current.selectedPayslip
        if (detail != null && detail.id == payslipId && !detail.hasPdf) {
            _uiState.update { it.copy(pdfError = PayslipsUiState.PDF_NOT_AVAILABLE) }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPdfLoading = true,
                    pdfError = null,
                    pendingPdfUrl = null,
                )
            }
            when (val result = apiClient.fetchMyPayslipPdfUrl(payslipId)) {
                is ApiResult.Success -> {
                    val url = result.data.url.trim()
                    if (isSafePdfUrl(url)) {
                        _uiState.update {
                            it.copy(
                                isPdfLoading = false,
                                pendingPdfUrl = url,
                                pdfError = null,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isPdfLoading = false,
                                pendingPdfUrl = null,
                                pdfError = PayslipsUiState.PDF_INVALID_URL,
                            )
                        }
                    }
                }
                is ApiResult.Failure -> {
                    val err = if (result.statusCode == 404) {
                        PayslipsUiState.PDF_NOT_AVAILABLE
                    } else {
                        result.message
                    }
                    _uiState.update {
                        it.copy(
                            isPdfLoading = false,
                            pendingPdfUrl = null,
                            pdfError = err,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isPdfLoading = false,
                            pendingPdfUrl = null,
                            pdfError = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Clears the one-shot signed PDF launch URL after the UI triggers `ACTION_VIEW`. */
    fun consumePendingPdfUrl() {
        _uiState.update { it.copy(pendingPdfUrl = null) }
    }

    fun openRequestAccessDialog() {
        _uiState.update { it.copy(showRequestAccessDialog = true) }
    }

    fun dismissRequestAccessDialog() {
        _uiState.update { it.copy(showRequestAccessDialog = false) }
    }

    fun submitAccessRequest(reason: String) {
        if (_uiState.value.isSubmittingAccessRequest) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAccessRequest = true) }
            val result = apiClient.createAccessRequest(
                request = CreateAccessRequestBody(
                    sectionKey = "payslips_me",
                    reason = reason.takeIf { it.isNotBlank() },
                ),
                idempotencyKey = UUID.randomUUID().toString(),
            )
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingAccessRequest = false,
                            accessRequestPending = true,
                        )
                    }
                }
                is ApiResult.Failure,
                is ApiResult.NetworkError,
                -> {
                    _uiState.update { it.copy(isSubmittingAccessRequest = false) }
                }
            }
        }
    }

    /** Toggles privacy masking of pay figures on the Pay Hero card (`me.js` `tog:mph`). */
    fun toggleHideAmounts() {
        _uiState.update { it.copy(hideAmounts = !it.hideAmounts) }
    }

    fun openAskAboutPayDialog() {
        _uiState.update {
            it.copy(
                showAskAboutPayDialog = true,
                payQuestionSent = false,
                payQuestionError = null,
            )
        }
    }

    fun dismissAskAboutPayDialog() {
        _uiState.update {
            it.copy(
                showAskAboutPayDialog = false,
                isSubmittingPayQuestion = false,
                payQuestionError = null,
            )
        }
    }

    /** Submits an employee payslip question against `POST /v1/payslips/me/{id}/problem`. */
    fun submitAskAboutPay(category: String, message: String) {
        val payslipId = _uiState.value.selectedPayslip?.id ?: return
        val trimmed = message.trim()
        if (trimmed.isEmpty() || _uiState.value.isSubmittingPayQuestion) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingPayQuestion = true, payQuestionError = null) }
            when (
                val res = apiClient.submitPayslipProblem(
                    payslipId = payslipId,
                    request = CreatePayslipProblemRequest(category = category, message = trimmed),
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingPayQuestion = false,
                            showAskAboutPayDialog = false,
                            payQuestionSent = true,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(isSubmittingPayQuestion = false, payQuestionError = res.message)
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(isSubmittingPayQuestion = false, payQuestionError = res.message)
                    }
                }
            }
        }
    }
}
