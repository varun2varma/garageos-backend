package com.garageos.modules.accountant.service;

import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.payment.PaymentMethod;
import com.garageos.modules.accountant.dto.response.AccountantTodayResponse;
import com.garageos.modules.accountant.dto.response.DailyCollectionsResponse;
import com.garageos.modules.accountant.dto.response.ReceivableInvoiceResponse;
import com.garageos.modules.accountant.dto.response.ReceivablesSummaryResponse;
import com.garageos.modules.accountant.dto.response.TaxSummaryResponse;
import com.garageos.modules.payment.dto.response.FinanceInvoiceResponse;
import com.garageos.modules.payment.dto.response.PaymentResponse;
import com.garageos.modules.settlement.service.PlatformSettlementService;
import org.springframework.data.domain.Page;

import java.time.LocalDate;

/**
 * Read-only finance views for the Accountant portal (ACCOUNTANT, OWNER). Garage scope always comes from
 * {@code GarageScope}: one garage (the caller's own, or an explicitly requested one the caller may access), or for an
 * OWNER all of their active garages when {@code allGarages} is set.
 */
public interface AccountantService {

    AccountantTodayResponse today(Long garageId, boolean allGarages);

    ReceivablesSummaryResponse receivables(Long garageId, boolean allGarages);

    Page<ReceivableInvoiceResponse> receivableInvoices(Long garageId, boolean allGarages, String bucket,
                                                        int page, int size);

    TaxSummaryResponse taxSummary(Long garageId, boolean allGarages, LocalDate from, LocalDate to);

    DailyCollectionsResponse dailyCollections(Long garageId, boolean allGarages, LocalDate from, LocalDate to);

    Page<PaymentResponse> transactions(Long garageId, boolean allGarages, LocalDate from, LocalDate to,
                                       PaymentMethod method, PaymentStatus invoicePaymentStatus, Long invoiceId,
                                       String query, int page, int size);

    Page<FinanceInvoiceResponse> invoices(Long garageId, boolean allGarages, InvoiceStatus invoiceStatus,
                                          PaymentStatus paymentStatus, boolean outstandingOnly, LocalDate from,
                                          LocalDate to, String query, int page, int size);

    /** Test-mode settlement module status (no real money moves). */
    PlatformSettlementService.Status settlementStatus();

    Page<PlatformSettlementService.SettlementRow> settlements(Long garageId, int page, int size);

    PlatformSettlementService.Totals settlementTotals(Long garageId);
}
