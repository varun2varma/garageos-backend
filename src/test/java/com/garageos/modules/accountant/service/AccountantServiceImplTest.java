package com.garageos.modules.accountant.service;

import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.identity.RoleCode;
import com.garageos.core.enums.payment.PaymentMethod;
import com.garageos.core.enums.payment.PaymentRecordStatus;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.accountant.dto.response.AccountantTodayResponse;
import com.garageos.modules.accountant.dto.response.DailyCollectionsResponse;
import com.garageos.modules.accountant.dto.response.ReceivableInvoiceResponse;
import com.garageos.modules.accountant.dto.response.ReceivablesSummaryResponse;
import com.garageos.modules.accountant.dto.response.TaxSummaryResponse;
import com.garageos.modules.accountant.repository.AccountantReadRepository;
import com.garageos.modules.accountant.repository.AccountantReadRepository.ActiveCredit;
import com.garageos.modules.accountant.repository.AccountantReadRepository.CountAmount;
import com.garageos.modules.accountant.repository.AccountantReadRepository.LegacyTotals;
import com.garageos.modules.accountant.repository.AccountantReadRepository.MethodRow;
import com.garageos.modules.accountant.repository.AccountantReadRepository.OpenInvoice;
import com.garageos.modules.accountant.repository.AccountantReadRepository.PaymentLine;
import com.garageos.modules.accountant.repository.AccountantReadRepository.RateRow;
import com.garageos.modules.accountant.repository.AccountantReadRepository.SnapshotTotals;
import com.garageos.modules.accountant.service.impl.AccountantServiceImpl;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.payment.dto.response.PaymentResponse;
import com.garageos.modules.payment.entity.Payment;
import com.garageos.modules.settlement.service.PlatformSettlementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountantServiceImplTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);
    private static final Set<Long> GARAGE = Set.of(4L);

    @Mock private AccountantReadRepository repository;
    @Mock private GarageScope garageScope;
    @Mock private PlatformSettlementService settlementService;

    private final GarageUserPrincipal principal = mock(GarageUserPrincipal.class);
    private AccountantServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AccountantServiceImpl(repository, garageScope, settlementService);
        ReflectionTestUtils.setField(service, "clock",
                Clock.fixed(TODAY.atTime(15, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()));
        when(garageScope.principal()).thenReturn(principal);
        when(garageScope.resolveGarageId(principal, null)).thenReturn(4L);
        when(garageScope.hasRole(principal, RoleCode.OWNER)).thenReturn(false);
        when(repository.openInvoices(anyCollection())).thenReturn(List.of());
        when(repository.activeCredits(anyCollection())).thenReturn(List.of());
        when(repository.paymentsByMethod(anyCollection(), any(), any())).thenReturn(List.of());
        when(repository.issuedInvoices(anyCollection(), any(), any())).thenReturn(new CountAmount(0, BigDecimal.ZERO));
    }

    private static OpenInvoice open(long id, int ageDays, String total, String paid) {
        return new OpenInvoice(id, TODAY.minusDays(ageDays).atTime(10, 0), new BigDecimal(total),
                new BigDecimal(paid), new BigDecimal(paid).signum() > 0 ? PaymentStatus.PARTIALLY_PAID : PaymentStatus.PENDING);
    }

    // ------------------------------------------------------------------ scope

    @Test
    void anAccountantIsLimitedToTheirOwnGarageEvenWhenAskingForAllGarages() {
        service.today(null, true);

        verify(garageScope, never()).allowedGarageIds(any());
        verify(repository).draftInvoices(GARAGE);
    }

    @Test
    void anOwnerMayReadAllOfTheirGarages() {
        when(garageScope.hasRole(principal, RoleCode.OWNER)).thenReturn(true);
        when(garageScope.allowedGarageIds(principal)).thenReturn(Set.of(4L, 9L));

        service.today(null, true);

        verify(repository).draftInvoices(Set.of(4L, 9L));
    }

    @Test
    void aGarageTheCallerCannotAccessIsRefusedByGarageScope() {
        when(garageScope.resolveGarageId(principal, 77L)).thenThrow(new BusinessException("This garage does not belong to you."));

        assertThatThrownBy(() -> service.receivables(77L, false)).isInstanceOf(BusinessException.class);
        verify(repository, never()).openInvoices(anyCollection());
    }

    // ------------------------------------------------------------------ today

    @Test
    void todayKeepsBilledAndCollectedSeparateAndCountsOnlyCreditPastItsDueDateAsOverdue() {
        when(repository.issuedInvoices(eq(GARAGE), eq(TODAY.atStartOfDay()), eq(TODAY.plusDays(1).atStartOfDay())))
                .thenReturn(new CountAmount(2, new BigDecimal("5900.00")));
        when(repository.paymentsByMethod(eq(GARAGE), any(), any())).thenReturn(List.of(
                new MethodRow(PaymentMethod.CASH, 1, new BigDecimal("500.00")),
                new MethodRow(PaymentMethod.UPI, 2, new BigDecimal("1250.50"))));
        when(repository.openInvoices(GARAGE)).thenReturn(List.of(
                open(1, 0, "1180.00", "0"),         // issued today, unpaid
                open(2, 40, "2000.00", "500.00"),   // part paid, credit overdue
                open(3, 5, "300.00", "0"),          // credit due today
                open(4, 3, "100.00", "100.00")));   // nothing left: not outstanding
        when(repository.activeCredits(GARAGE)).thenReturn(List.of(
                new ActiveCredit(2L, TODAY.minusDays(3)),
                new ActiveCredit(3L, TODAY),
                new ActiveCredit(99L, TODAY.minusDays(10)))); // invoice no longer outstanding
        when(repository.draftInvoices(GARAGE)).thenReturn(1L);

        AccountantTodayResponse r = service.today(null, false);

        assertThat(r.getDate()).isEqualTo(TODAY);
        assertThat(r.getInvoicesIssuedCount()).isEqualTo(2);
        assertThat(r.getInvoicesBilledMinor()).isEqualTo(590_000);
        assertThat(r.getPaymentsCount()).isEqualTo(3);
        assertThat(r.getCollectedMinor()).isEqualTo(175_050);
        assertThat(r.getByMethod().get(0).getMethod()).isEqualTo("UPI");
        assertThat(r.getPendingCollectionsCount()).isEqualTo(3);
        assertThat(r.getPendingCollectionsMinor()).isEqualTo(118_000 + 150_000 + 30_000);
        assertThat(r.getPartiallyPaidCount()).isEqualTo(1);
        assertThat(r.getUnpaidIssuedTodayCount()).isEqualTo(1);
        assertThat(r.getUnpaidIssuedTodayMinor()).isEqualTo(118_000);
        assertThat(r.getCreditActiveCount()).isEqualTo(3);
        assertThat(r.getCreditOverdueCount()).isEqualTo(1);
        assertThat(r.getCreditOverdueMinor()).isEqualTo(150_000);
        assertThat(r.getCreditDueTodayCount()).isEqualTo(1);
        assertThat(r.getDraftInvoiceCount()).isEqualTo(1);
        assertThat(r.getOldestOpenInvoiceDays()).isEqualTo(40);
    }

    @Test
    void todayWithNothingOutstandingHasNoOldestAge() {
        assertThat(service.today(null, false).getOldestOpenInvoiceDays()).isNull();
    }

    // ------------------------------------------------------------------ receivables

    @Test
    void receivablesAreAgedByDaysSinceIssueIntoFourBuckets() {
        when(repository.openInvoices(GARAGE)).thenReturn(List.of(
                open(1, 0, "100.00", "0"),
                open(2, 30, "200.00", "0"),
                open(3, 31, "300.00", "100.00"),
                open(4, 75, "400.00", "0"),
                open(5, 120, "500.00", "0")));

        ReceivablesSummaryResponse r = service.receivables(null, false);

        assertThat(r.getAgeBasis()).isEqualTo("DAYS_SINCE_ISSUE");
        assertThat(r.getInvoiceCount()).isEqualTo(5);
        assertThat(r.getTotalOutstandingMinor()).isEqualTo(140_000);
        assertThat(r.getBuckets()).extracting(ReceivablesSummaryResponse.Bucket::getKey)
                .containsExactly("DAYS_0_30", "DAYS_31_60", "DAYS_61_90", "DAYS_OVER_90");
        assertThat(r.getBuckets()).extracting(ReceivablesSummaryResponse.Bucket::getCount).containsExactly(2L, 1L, 1L, 1L);
        assertThat(r.getBuckets()).extracting(ReceivablesSummaryResponse.Bucket::getOutstandingMinor)
                .containsExactly(30_000L, 20_000L, 40_000L, 50_000L);
        assertThat(r.getBuckets().get(3).getToDays()).isNull();
    }

    @Test
    void followUpListPutsOverdueCreditFirstThenTheOldestAndPagesInMemory() {
        when(repository.openInvoices(GARAGE)).thenReturn(List.of(
                open(1, 10, "100.00", "0"),
                open(2, 80, "200.00", "0"),
                open(3, 5, "300.00", "0")));
        when(repository.activeCredits(GARAGE)).thenReturn(List.of(new ActiveCredit(3L, TODAY.minusDays(2))));
        when(repository.invoicesByIds(eq(GARAGE), anyCollection())).thenReturn(List.of());

        Page<ReceivableInvoiceResponse> page = service.receivableInvoices(null, false, null, 0, 2);

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).extracting(ReceivableInvoiceResponse::getInvoiceId).containsExactly(3L, 2L);
        ReceivableInvoiceResponse first = page.getContent().get(0);
        assertThat(first.isCreditOverdue()).isTrue();
        assertThat(first.getDaysPastCreditDue()).isEqualTo(2);
        assertThat(first.getOutstandingMinor()).isEqualTo(30_000);
        assertThat(page.getContent().get(1).getBucket()).isEqualTo("DAYS_61_90");
        assertThat(page.getContent().get(1).getDaysPastCreditDue()).isNull();

        Page<ReceivableInvoiceResponse> old = service.receivableInvoices(null, false, "DAYS_61_90", 0, 20);
        assertThat(old.getContent()).extracting(ReceivableInvoiceResponse::getInvoiceId).containsExactly(2L);
    }

    @Test
    void anUnknownBucketIsRefused() {
        assertThatThrownBy(() -> service.receivableInvoices(null, false, "LATER", 0, 20))
                .isInstanceOf(BusinessException.class);
    }

    // ------------------------------------------------------------------ tax

    @Test
    void taxSummaryReportsPersistedSnapshotsAndLegacyInvoicesSeparatelyWithoutCess() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        when(repository.snapshotTotals(eq(GARAGE), any(), any())).thenReturn(new SnapshotTotals(3,
                new BigDecimal("540.00"), new BigDecimal("180.00"), new BigDecimal("180.00"), new BigDecimal("180.00"),
                new BigDecimal("0.40"), BigDecimal.ZERO, new BigDecimal("3540.40"), 2, 1));
        when(repository.snapshotTaxableValue(eq(GARAGE), any(), any())).thenReturn(new BigDecimal("3000.00"));
        when(repository.snapshotByRate(eq(GARAGE), any(), any())).thenReturn(List.of(
                new RateRow(new BigDecimal("18.00"), 4, new BigDecimal("3000.00"), new BigDecimal("180.00"),
                        new BigDecimal("180.00"), new BigDecimal("180.00"), new BigDecimal("540.00"))));
        when(repository.legacyTotals(eq(GARAGE), any(), any())).thenReturn(new LegacyTotals(1,
                new BigDecimal("1000.00"), new BigDecimal("50.00"), new BigDecimal("171.00"), new BigDecimal("1121.00")));
        when(repository.cancelledInvoices(eq(GARAGE), any(), any())).thenReturn(2L);

        TaxSummaryResponse r = service.taxSummary(null, false, from, TODAY);

        verify(repository).snapshotTotals(GARAGE, from.atStartOfDay(), TODAY.plusDays(1).atStartOfDay());
        assertThat(r.getSource()).isEqualTo("INVOICE_SNAPSHOT");
        assertThat(r.getSnapshotInvoiceCount()).isEqualTo(3);
        assertThat(r.getTaxableValueMinor()).isEqualTo(300_000);
        assertThat(r.getCgstMinor()).isEqualTo(18_000);
        assertThat(r.getSgstMinor()).isEqualTo(18_000);
        assertThat(r.getIgstMinor()).isEqualTo(18_000);
        assertThat(r.getTaxTotalMinor()).isEqualTo(54_000);
        assertThat(r.getRoundOffMinor()).isEqualTo(40);
        assertThat(r.getIntraStateCount()).isEqualTo(2);
        assertThat(r.getInterStateCount()).isEqualTo(1);
        assertThat(r.isCessRecorded()).isFalse();
        assertThat(r.getByRate()).hasSize(1);
        assertThat(r.getByRate().get(0).getTaxableValueMinor()).isEqualTo(300_000);
        assertThat(r.getLegacyInvoiceCount()).isEqualTo(1);
        assertThat(r.getLegacyGstMinor()).isEqualTo(17_100);
        assertThat(r.getCancelledInvoiceCount()).isEqualTo(2);
    }

    @Test
    void taxSummaryWithoutSnapshotInvoicesDoesNotSumLines() {
        when(repository.snapshotTotals(eq(GARAGE), any(), any())).thenReturn(new SnapshotTotals(0, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0));
        when(repository.snapshotByRate(eq(GARAGE), any(), any())).thenReturn(List.of());
        when(repository.legacyTotals(eq(GARAGE), any(), any())).thenReturn(new LegacyTotals(0, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));

        TaxSummaryResponse r = service.taxSummary(null, false, null, null);

        assertThat(r.getFrom()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(r.getTo()).isEqualTo(TODAY);
        assertThat(r.getTaxableValueMinor()).isZero();
        verify(repository, never()).snapshotTaxableValue(anyCollection(), any(), any());
    }

    @Test
    void periodsMustBeOrderedAndAtMostAYear() {
        assertThatThrownBy(() -> service.taxSummary(null, false, TODAY, TODAY.minusDays(1)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("end date");
        assertThatThrownBy(() -> service.dailyCollections(null, false, TODAY.minusDays(400), TODAY))
                .isInstanceOf(BusinessException.class).hasMessageContaining("366");
    }

    // ------------------------------------------------------------------ collections

    @Test
    void dailyCollectionsGroupRecordedPaymentsByDayAndMethod() {
        LocalDate from = TODAY.minusDays(6);
        when(repository.paymentLines(GARAGE, from.atStartOfDay(), TODAY.plusDays(1).atStartOfDay())).thenReturn(List.of(
                new PaymentLine(TODAY.minusDays(2).atTime(9, 0), PaymentMethod.CASH, new BigDecimal("100.00")),
                new PaymentLine(TODAY.minusDays(2).atTime(18, 0), PaymentMethod.UPI, new BigDecimal("250.00")),
                new PaymentLine(TODAY.atTime(11, 0), PaymentMethod.UPI, new BigDecimal("50.25"))));

        DailyCollectionsResponse r = service.dailyCollections(null, false, from, TODAY);

        assertThat(r.getPaymentCount()).isEqualTo(3);
        assertThat(r.getCollectedMinor()).isEqualTo(40_025);
        assertThat(r.getDays()).extracting(DailyCollectionsResponse.Day::getDate)
                .containsExactly(TODAY.minusDays(2), TODAY);
        assertThat(r.getDays().get(0).getCollectedMinor()).isEqualTo(35_000);
        assertThat(r.getDays().get(0).getByMethod()).hasSize(2);
        assertThat(r.getByMethod().get(0).getMethod()).isEqualTo("UPI");
        assertThat(r.getByMethod().get(0).getTotalMinor()).isEqualTo(30_025);
    }

    // ------------------------------------------------------------------ searches

    @Test
    void transactionsTrimTheQueryClampThePageAndMapRows() {
        Payment payment = payment();
        when(repository.searchPayments(eq(GARAGE), any(), any(), eq(PaymentMethod.UPI), isNull(), isNull(),
                eq("INV-7"), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(payment), inv.getArgument(7), 1));
        when(repository.paidTotals(anyCollection())).thenReturn(Map.of(7L, new BigDecimal("400.00")));
        when(repository.userNames(anyCollection())).thenReturn(Map.of(12L, "Asha Rao"));

        Page<PaymentResponse> page = service.transactions(null, false, null, null, PaymentMethod.UPI, null, null,
                "  INV-7 ", 0, 500);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        ArgumentCaptor<LocalDateTime> to = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(repository).searchPayments(eq(GARAGE), any(), to.capture(), any(), any(), any(), any(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        assertThat(to.getValue()).isEqualTo(TODAY.plusDays(1).atStartOfDay());

        PaymentResponse row = page.getContent().get(0);
        assertThat(row.getReceiptNumber()).isEqualTo("RCP-000070");
        assertThat(row.getInvoiceNumber()).isEqualTo("INV-7");
        assertThat(row.getReceivedByName()).isEqualTo("Asha Rao");
        assertThat(row.getInvoiceOutstanding()).isEqualByComparingTo("780.00");
    }

    @Test
    void invoicesPassBothStatusFiltersAndTheIssueWindow() {
        when(repository.searchInvoices(anyCollection(), any(), any(), anyBoolean(), any(), any(), any(), any()))
                .thenReturn(Page.empty(PageRequest.of(0, 20)));

        service.invoices(null, false, InvoiceStatus.GENERATED, PaymentStatus.PARTIALLY_PAID, true, TODAY, TODAY,
                " ", 0, 20);

        verify(repository).searchInvoices(eq(GARAGE), eq(InvoiceStatus.GENERATED), eq(PaymentStatus.PARTIALLY_PAID),
                eq(true), eq(TODAY.atStartOfDay()), eq(TODAY.plusDays(1).atStartOfDay()), isNull(), any(Pageable.class));
    }

    // ------------------------------------------------------------------ settlements

    @Test
    void settlementsAreReadThroughTheTestModeModuleForTheCallersGarages() {
        PlatformSettlementService.Totals totals =
                new PlatformSettlementService.Totals(true, 1, 100, 1, 99, 1, 99, 0, 0);
        when(settlementService.totalsForOwner(principal, null)).thenReturn(totals);
        when(settlementService.status()).thenReturn(
                new PlatformSettlementService.Status(true, "SIMULATED", 50, "Test mode"));

        assertThat(service.settlementTotals(null)).isSameAs(totals);
        assertThat(service.settlementStatus().enabled()).isTrue();
        service.settlements(4L, 0, 20);
        verify(settlementService).listForOwner(principal, 4L, 0, 20);
    }

    private static Payment payment() {
        JobCard jobCard = new JobCard();
        jobCard.setJobCardNumber("JC-7");
        Estimate estimate = new Estimate();
        estimate.setJobCard(jobCard);
        Invoice invoice = new Invoice();
        ReflectionTestUtils.setField(invoice, "id", 7L);
        invoice.setInvoiceNumber("INV-7");
        invoice.setEstimate(estimate);
        invoice.setGrandTotal(new BigDecimal("1180.00"));
        invoice.setPaymentStatus(PaymentStatus.PARTIALLY_PAID);
        Payment p = new Payment();
        ReflectionTestUtils.setField(p, "id", 70L);
        p.setInvoice(invoice);
        p.setGarageId(4L);
        p.setAmount(new BigDecimal("400.00"));
        p.setMethod(PaymentMethod.UPI);
        p.setReceivedByUserId(12L);
        p.setStatus(PaymentRecordStatus.COMPLETED);
        p.setPaidAt(TODAY.atTime(10, 0));
        return p;
    }
}
