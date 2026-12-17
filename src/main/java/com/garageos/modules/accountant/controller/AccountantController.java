package com.garageos.modules.accountant.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.payment.PaymentMethod;
import com.garageos.modules.accountant.dto.response.AccountantTodayResponse;
import com.garageos.modules.accountant.dto.response.DailyCollectionsResponse;
import com.garageos.modules.accountant.dto.response.ReceivableInvoiceResponse;
import com.garageos.modules.accountant.dto.response.ReceivablesSummaryResponse;
import com.garageos.modules.accountant.dto.response.TaxSummaryResponse;
import com.garageos.modules.accountant.service.AccountantService;
import com.garageos.modules.payment.dto.response.FinanceInvoiceResponse;
import com.garageos.modules.payment.dto.response.PaymentResponse;
import com.garageos.modules.settlement.service.PlatformSettlementService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Read-only Accountant portal APIs (ACCOUNTANT, OWNER). No endpoint here writes; recording a payment stays on
 * {@code POST /api/v1/payments}. Garage scope is resolved by the service through {@code GarageScope}
 * ({@code garageId} must be accessible to the caller; {@code allGarages} is honoured for an OWNER only).
 */
@RestController
@RequestMapping("/api/v1/accountant")
@RequiredArgsConstructor
@PreAuthorize(AccountantController.READ_ROLES)
public class AccountantController {

    static final String READ_ROLES = "hasAnyRole('ACCOUNTANT', 'OWNER')";

    private final AccountantService service;

    @GetMapping("/today")
    public ResponseEntity<ApiResponse<AccountantTodayResponse>> today(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages) {

        return ApiResponseUtil.success("Today's summary fetched.", service.today(garageId, allGarages));
    }

    @GetMapping("/receivables")
    public ResponseEntity<ApiResponse<ReceivablesSummaryResponse>> receivables(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages) {

        return ApiResponseUtil.success("Receivables fetched.", service.receivables(garageId, allGarages));
    }

    @GetMapping("/receivables/invoices")
    public ResponseEntity<ApiResponse<Page<ReceivableInvoiceResponse>>> receivableInvoices(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages,
            @RequestParam(required = false) String bucket,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return ApiResponseUtil.success("Receivable invoices fetched.",
                service.receivableInvoices(garageId, allGarages, bucket, page, size));
    }

    @GetMapping("/tax-summary")
    public ResponseEntity<ApiResponse<TaxSummaryResponse>> taxSummary(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        return ApiResponseUtil.success("Tax summary fetched.", service.taxSummary(garageId, allGarages, from, to));
    }

    @GetMapping("/collections/daily")
    public ResponseEntity<ApiResponse<DailyCollectionsResponse>> dailyCollections(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        return ApiResponseUtil.success("Daily collections fetched.",
                service.dailyCollections(garageId, allGarages, from, to));
    }

    @GetMapping("/transactions")
    public ResponseEntity<ApiResponse<Page<PaymentResponse>>> transactions(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) PaymentMethod method,
            @RequestParam(required = false) PaymentStatus invoicePaymentStatus,
            @RequestParam(required = false) Long invoiceId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return ApiResponseUtil.success("Transactions fetched.", service.transactions(garageId, allGarages, from, to,
                method, invoicePaymentStatus, invoiceId, q, page, size));
    }

    @GetMapping("/invoices")
    public ResponseEntity<ApiResponse<Page<FinanceInvoiceResponse>>> invoices(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages,
            @RequestParam(required = false) InvoiceStatus invoiceStatus,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(defaultValue = "false") boolean outstandingOnly,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return ApiResponseUtil.success("Invoices fetched.", service.invoices(garageId, allGarages, invoiceStatus,
                paymentStatus, outstandingOnly, from, to, q, page, size));
    }

    /** TEST MODE: whether the simulated settlement module is on (no real money moves). */
    @GetMapping("/settlements/status")
    public ResponseEntity<ApiResponse<PlatformSettlementService.Status>> settlementStatus() {
        return ApiResponseUtil.success("Settlement status fetched.", service.settlementStatus());
    }

    @GetMapping("/settlements")
    public ResponseEntity<ApiResponse<Page<PlatformSettlementService.SettlementRow>>> settlements(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return ApiResponseUtil.success("Settlements fetched.", service.settlements(garageId, page, size));
    }

    @GetMapping("/settlements/summary")
    public ResponseEntity<ApiResponse<PlatformSettlementService.Totals>> settlementSummary(
            @RequestParam(required = false) Long garageId) {

        return ApiResponseUtil.success("Settlement summary fetched.", service.settlementTotals(garageId));
    }
}
