package space.thefive.hr.feature.billing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.BillingOverviewResponse
import space.thefive.hr.core.network.CreateAccessRequestBody
import space.thefive.hr.core.network.isPlaySafeInvoicePdfUrl
import java.util.UUID

/** One-shot downloaded PDF bytes waiting to be handed to the local PDF viewer via FileProvider. */
data class PendingPdfDocument(
    val fileName: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PendingPdfDocument) return false
        return fileName == other.fileName && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * fileName.hashCode() + bytes.contentHashCode()
}

/**
 * Immutable UI state for Slice 10 Google Play-compliant view-only Billing (`feature/billing`).
 */
data class BillingUiState(
    val isLoading: Boolean = true,
    val overview: BillingOverviewResponse? = null,
    val loadingPdfInvoiceId: String? = null,
    val pendingPdfUrl: String? = null,
    val pendingPdfDocument: PendingPdfDocument? = null,
    val errorMessage: String? = null,
    val isDenied: Boolean = false,
    val showRequestAccessDialog: Boolean = false,
    val grantorCount: Int = 0,
    val accessRequestPending: Boolean = false,
    val isSubmittingAccessRequest: Boolean = false,
) {
    companion object {
        const val ERROR_NETWORK = "bil_error_network"
        const val ERROR_GENERIC = "bil_error_generic"
        const val ERROR_UNSAFE_PDF_URL = "bil_error_unsafe_pdf"
        const val ERROR_PDF_UNAVAILABLE = "bil_error_pdf_unavailable"
    }
}

/**
 * State holder for Slice 10 view-only Billing (`ANDROID-PLAY-001`):
 * loads current plan, active seats, Dina monthly credits, renewal date, and invoice history;
 * validates short-lived invoice PDF URLs against [isPlaySafeInvoicePdfUrl]; and triggers
 * `RequestAccessDialog(sectionKey = "billing")` on HTTP 403.
 */
class BillingViewModel(
    private val apiClient: ApiV1Client,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BillingUiState())
    val uiState: StateFlow<BillingUiState> = _uiState.asStateFlow()

    /** Loads the view-only billing overview from `GET /v1/billing/summary` and `GET /v1/billing/invoices`. */
    fun loadBilling() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    isDenied = false,
                )
            }
            when (val result = apiClient.fetchBillingOverview()) {
                is ApiResult.Success -> {
                    val data = result.data
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            overview = data,
                            grantorCount = data.grantorCount ?: state.grantorCount,
                            isDenied = false,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                overview = null,
                                isDenied = true,
                                showRequestAccessDialog = true,
                                errorMessage = null,
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                errorMessage = resolveFailureMarker(result),
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = BillingUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    /**
     * Requests a short-lived signed invoice PDF URL and verifies it with [isPlaySafeInvoicePdfUrl]
     * before publishing [BillingUiState.pendingPdfUrl]. Payment/checkout/stripe URLs are rejected
     * with [BillingUiState.ERROR_UNSAFE_PDF_URL].
     */
    fun requestInvoicePdf(invoiceId: String) {
        val current = _uiState.value
        if (current.loadingPdfInvoiceId != null) return
        val invoice = current.overview?.invoices?.firstOrNull { it.id == invoiceId }
        if (invoice != null && !invoice.hasPdf) {
            _uiState.update { it.copy(errorMessage = BillingUiState.ERROR_PDF_UNAVAILABLE) }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    loadingPdfInvoiceId = invoiceId,
                    pendingPdfUrl = null,
                    pendingPdfDocument = null,
                    errorMessage = null,
                )
            }
            when (val result = apiClient.fetchBillingInvoicePdfUrl(invoiceId)) {
                is ApiResult.Success -> {
                    val bytes = result.data.pdfBytes
                    val url = result.data.url.trim()
                    if (bytes != null && bytes.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                loadingPdfInvoiceId = null,
                                pendingPdfUrl = null,
                                pendingPdfDocument = PendingPdfDocument(
                                    fileName = result.data.fileName ?: "invoice-$invoiceId.pdf",
                                    bytes = bytes,
                                ),
                                errorMessage = null,
                            )
                        }
                    } else if (isPlaySafeInvoicePdfUrl(url)) {
                        _uiState.update {
                            it.copy(
                                loadingPdfInvoiceId = null,
                                pendingPdfUrl = url,
                                pendingPdfDocument = null,
                                errorMessage = null,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                loadingPdfInvoiceId = null,
                                pendingPdfUrl = null,
                                pendingPdfDocument = null,
                                errorMessage = BillingUiState.ERROR_UNSAFE_PDF_URL,
                            )
                        }
                    }
                }
                is ApiResult.Failure -> {
                    when (result.statusCode) {
                        HTTP_FORBIDDEN -> {
                            _uiState.update {
                                it.copy(
                                    loadingPdfInvoiceId = null,
                                    pendingPdfUrl = null,
                                    isDenied = true,
                                    showRequestAccessDialog = true,
                                    errorMessage = null,
                                )
                            }
                        }
                        HTTP_NOT_FOUND -> {
                            _uiState.update {
                                it.copy(
                                    loadingPdfInvoiceId = null,
                                    pendingPdfUrl = null,
                                    errorMessage = BillingUiState.ERROR_PDF_UNAVAILABLE,
                                )
                            }
                        }
                        else -> {
                            _uiState.update {
                                it.copy(
                                    loadingPdfInvoiceId = null,
                                    pendingPdfUrl = null,
                                    errorMessage = resolveFailureMarker(result),
                                )
                            }
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            loadingPdfInvoiceId = null,
                            pendingPdfUrl = null,
                            errorMessage = BillingUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    /** Clears the one-shot Play-safe invoice PDF URL or local PDF payload once handed off by the UI. */
    fun consumePendingPdfUrl() {
        _uiState.update { it.copy(pendingPdfUrl = null, pendingPdfDocument = null) }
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
                    sectionKey = SECTION_KEY_BILLING,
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

    private fun resolveFailureMarker(failure: ApiResult.Failure): String {
        val msg = failure.message.trim()
        if (msg.isEmpty() ||
            msg == "invalid_envelope" ||
            msg.startsWith("Request failed (")
        ) {
            return BillingUiState.ERROR_GENERIC
        }
        return msg
    }

    companion object {
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        const val SECTION_KEY_BILLING = "billing"
    }
}
