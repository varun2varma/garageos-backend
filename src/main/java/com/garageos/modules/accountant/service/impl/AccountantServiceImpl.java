package com.garageos.modules.accountant.service.impl;

import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.identity.RoleCode;
import com.garageos.core.enums.payment.PaymentMethod;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.accountant.dto.response.AccountantMethodTotal;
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
import com.garageos.modules.accountant.repository.AccountantReadRepository.SnapshotTotals;
import com.garageos.modules.accountant.service.AccountantService;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.payment.dto.response.FinanceInvoiceResponse;
import com.garageos.modules.payment.dto.response.PaymentResponse;
import com.garageos.modules.payment.entity.Payment;
import com.garageos.modules.settlement.service.PlatformSettlementService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-only Accountant views. Billed (invoices issued) and collected (payments recorded) are always reported as
 * separate figures; tax comes from persisted invoice snapshots only; nothing here writes.
 *
 * <p>"Today" and day boundaries use the server's local date, exactly as the existing {@code /payments/summary} does,
 * so both report the same day.
 */
@Service
@RequiredArgsConstructor
public class AccountantServiceImpl implements AccountantService {

    static final String CURRENCY = "INR";
    static final int MAX_PAGE_SIZE = 100;
    static final int MAX_RANGE_DAYS = 366;
    private static final LocalDate EARLIEST = LocalDate.of(2000, 1, 1);

    /** Ageing buckets by days since issue: key, from (inclusive), to (inclusive, null = open-ended). */
    static final List<Object[]> BUCKETS = List.of(
            new Object[]{"DAYS_0_30", 0, 30},
            new Object[]{"DAYS_31_60", 31, 60},
            new Object[]{"DAYS_61_90", 61, 90},
            new Object[]{"DAYS_OVER_90", 91, null});

    private final AccountantReadRepository repository;
    private final GarageScope garageScope;
    private final PlatformSettlementService settlementService;

    /** Replaceable in unit tests. */
    private Clock clock = Clock.systemDefaultZone();

    // ------------------------------------------------------------------
    // Today
    // ------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public AccountantTodayResponse today(Long garageId, boolean allGarages) {

        Set<Long> garages = resolveGarageIds(garageId, allGarages);
        LocalDate today = LocalDate.now(clock);
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();

        CountAmount issued = repository.issuedInvoices(garages, start, end);
        List<AccountantMethodTotal> byMethod = methodTotals(repository.paymentsByMethod(garages, start, end));
        long paymentsCount = byMethod.stream().mapToLong(AccountantMethodTotal::getCount).sum();
        long collected = byMethod.stream().mapToLong(AccountantMethodTotal::getTotalMinor).sum();

        List<OpenInvoice> open = openWithBalance(garages);
        long pendingMinor = open.stream().mapToLong(AccountantServiceImpl::outstandingMinor).sum();
        long partiallyPaid = open.stream().filter(o -> o.paymentStatus() == PaymentStatus.PARTIALLY_PAID).count();
        List<OpenInvoice> unpaidToday = open.stream()
                .filter(o -> o.generatedAt() != null && !o.generatedAt().isBefore(start))
                .toList();
        Long oldest = open.stream()
                .map(o -> ageDays(o, today))
                .max(Long::compare)
                .orElse(null);

        CreditPosition credit = creditPosition(garages, open, today);

        return AccountantTodayResponse.builder()
                .date(today)
                .currency(CURRENCY)
                .invoicesIssuedCount(issued.count())
                .invoicesBilledMinor(minor(issued.amount()))
                .paymentsCount(paymentsCount)
                .collectedMinor(collected)
                .byMethod(byMethod)
                .pendingCollectionsCount(open.size())
                .pendingCollectionsMinor(pendingMinor)
                .partiallyPaidCount(partiallyPaid)
                .unpaidIssuedTodayCount(unpaidToday.size())
                .unpaidIssuedTodayMinor(unpaidToday.stream().mapToLong(AccountantServiceImpl::outstandingMinor).sum())
                .creditActiveCount(credit.activeCount)
                .creditOverdueCount(credit.overdueCount)
                .creditOverdueMinor(credit.overdueMinor)
                .creditDueTodayCount(credit.dueTodayCount)
                .draftInvoiceCount(repository.draftInvoices(garages))
                .oldestOpenInvoiceDays(oldest)
                .build();
    }

    // ------------------------------------------------------------------
    // Receivables
    // ------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public ReceivablesSummaryResponse receivables(Long garageId, boolean allGarages) {

        Set<Long> garages = resolveGarageIds(garageId, allGarages);
        LocalDate today = LocalDate.now(clock);
        List<OpenInvoice> open = openWithBalance(garages);

        List<ReceivablesSummaryResponse.Bucket> buckets = new ArrayList<>();
        for (Object[] b : BUCKETS) {
            String key = (String) b[0];
            List<OpenInvoice> in = open.stream().filter(o -> key.equals(bucketOf(ageDays(o, today)))).toList();
            buckets.add(ReceivablesSummaryResponse.Bucket.builder()
                    .key(key)
                    .fromDays((Integer) b[1])
                    .toDays((Integer) b[2])
                    .count(in.size())
                    .outstandingMinor(in.stream().mapToLong(AccountantServiceImpl::outstandingMinor).sum())
                    .build());
        }

        CreditPosition credit = creditPosition(garages, open, today);

        return ReceivablesSummaryResponse.builder()
                .asOf(today)
                .currency(CURRENCY)
                .ageBasis("DAYS_SINCE_ISSUE")
                .invoiceCount(open.size())
                .partiallyPaidCount(open.stream()
                        .filter(o -> o.paymentStatus() == PaymentStatus.PARTIALLY_PAID).count())
                .totalOutstandingMinor(open.stream().mapToLong(AccountantServiceImpl::outstandingMinor).sum())
                .buckets(buckets)
                .creditOverdueCount(credit.overdueCount)
                .creditOverdueMinor(credit.overdueMinor)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReceivableInvoiceResponse> receivableInvoices(
            Long garageId, boolean allGarages, String bucket, int page, int size) {

        String bucketKey = blankToNull(bucket);
        if (bucketKey != null && BUCKETS.stream().noneMatch(b -> b[0].equals(bucketKey))) {
            throw new BusinessException("Unknown ageing bucket.");
        }

        Set<Long> garages = resolveGarageIds(garageId, allGarages);
        LocalDate today = LocalDate.now(clock);
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));

        Map<Long, LocalDate> creditDue = creditDueDates(garages);

        // Follow-up order: overdue Owner credit first, then the invoices that have waited longest.
        List<OpenInvoice> open = openWithBalance(garages).stream()
                .filter(o -> bucketKey == null || bucketKey.equals(bucketOf(ageDays(o, today))))
                .sorted(Comparator.comparing((OpenInvoice o) -> {
                            LocalDate due = creditDue.get(o.invoiceId());
                            return due != null && due.isBefore(today) ? 0 : 1;
                        })
                        .thenComparing(Comparator.comparing((OpenInvoice o) -> ageDays(o, today)).reversed())
                        .thenComparing(OpenInvoice::invoiceId))
                .toList();

        int from = (int) Math.min(pageable.getOffset(), open.size());
        int to = Math.min(from + pageable.getPageSize(), open.size());
        List<OpenInvoice> slice = open.subList(from, to);

        Map<Long, Invoice> invoices = repository
                .invoicesByIds(garages, slice.stream().map(OpenInvoice::invoiceId).toList())
                .stream().collect(Collectors.toMap(Invoice::getId, Function.identity(), (a, b) -> a));

        List<ReceivableInvoiceResponse> rows = new ArrayList<>();
        for (OpenInvoice o : slice) {
            Invoice invoice = invoices.get(o.invoiceId());
            JobCard jobCard = invoice == null ? null : invoice.getEstimate().getJobCard();
            long age = ageDays(o, today);
            LocalDate due = creditDue.get(o.invoiceId());
            rows.add(ReceivableInvoiceResponse.builder()
                    .invoiceId(o.invoiceId())
                    .invoiceNumber(invoice == null ? null : invoice.getInvoiceNumber())
                    .jobCardNumber(jobCard == null ? null : jobCard.getJobCardNumber())
                    .customerName(jobCard == null || jobCard.getCustomer() == null
                            ? null : jobCard.getCustomer().getFullName())
                    .vehicleRegistration(jobCard == null || jobCard.getVehicle() == null
                            ? null : jobCard.getVehicle().getRegistrationNumber())
                    .invoiceStatus(invoice == null ? null : invoice.getInvoiceStatus().name())
                    .paymentStatus(o.paymentStatus() == null ? null : o.paymentStatus().name())
                    .generatedAt(o.generatedAt())
                    .ageDays(age)
                    .bucket(bucketOf(age))
                    .subtotalMinor(invoice == null ? null : minor(invoice.getSubtotal()))
                    .discountMinor(invoice == null ? null : minor(invoice.getDiscount()))
                    .gstMinor(invoice == null ? null : minor(invoice.getGst()))
                    .grandTotalMinor(minor(o.grandTotal()))
                    .paidMinor(minor(o.paid()))
                    .outstandingMinor(outstandingMinor(o))
                    .creditDueDate(due)
                    .creditOverdue(due != null && due.isBefore(today))
                    .daysPastCreditDue(due != null && due.isBefore(today)
                            ? ChronoUnit.DAYS.between(due, today) : null)
                    .build());
        }

        return new PageImpl<>(rows, pageable, open.size());
    }

    // ------------------------------------------------------------------
    // Tax summary
    // ------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public TaxSummaryResponse taxSummary(Long garageId, boolean allGarages, LocalDate from, LocalDate to) {

        Set<Long> garages = resolveGarageIds(garageId, allGarages);
        LocalDate today = LocalDate.now(clock);
        LocalDate fromDate = from == null ? today.withDayOfMonth(1) : from;
        LocalDate toDate = to == null ? today : to;
        requireRange(fromDate, toDate);

        LocalDateTime start = fromDate.atStartOfDay();
        LocalDateTime end = toDate.plusDays(1).atStartOfDay();

        SnapshotTotals snap = repository.snapshotTotals(garages, start, end);
        LegacyTotals legacy = repository.legacyTotals(garages, start, end);

        List<TaxSummaryResponse.RateRow> byRate = repository.snapshotByRate(garages, start, end).stream()
                .map(r -> TaxSummaryResponse.RateRow.builder()
                        .ratePercent(r.ratePercent())
                        .lineCount(r.lines())
                        .taxableValueMinor(minor(r.taxable()))
                        .cgstMinor(minor(r.cgst()))
                        .sgstMinor(minor(r.sgst()))
                        .igstMinor(minor(r.igst()))
                        .taxMinor(minor(r.tax()))
                        .build())
                .toList();

        return TaxSummaryResponse.builder()
                .from(fromDate)
                .to(toDate)
                .currency(CURRENCY)
                .source("INVOICE_SNAPSHOT")
                .snapshotInvoiceCount(snap.count())
                .taxableValueMinor(snap.count() == 0 ? 0 : minor(repository.snapshotTaxableValue(garages, start, end)))
                .cgstMinor(minor(snap.cgst()))
                .sgstMinor(minor(snap.sgst()))
                .igstMinor(minor(snap.igst()))
                .taxTotalMinor(minor(snap.taxTotal()))
                .roundOffMinor(minor(snap.roundOff()))
                .grandTotalMinor(minor(snap.grandTotal()))
                .intraStateCount(snap.intraState())
                .interStateCount(snap.interState())
                .cessRecorded(false)
                .byRate(byRate)
                .legacyInvoiceCount(legacy.count())
                .legacySubtotalMinor(minor(legacy.subtotal()))
                .legacyDiscountMinor(minor(legacy.discount()))
                .legacyGstMinor(minor(legacy.gst()))
                .legacyGrandTotalMinor(minor(legacy.grandTotal()))
                .cancelledInvoiceCount(repository.cancelledInvoices(garages, start, end))
                .build();
    }

    // ------------------------------------------------------------------
    // Daily collections
    // ------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public DailyCollectionsResponse dailyCollections(Long garageId, boolean allGarages, LocalDate from, LocalDate to) {

        Set<Long> garages = resolveGarageIds(garageId, allGarages);
        LocalDate today = LocalDate.now(clock);
        LocalDate toDate = to == null ? today : to;
        LocalDate fromDate = from == null ? toDate.minusDays(29) : from;
        requireRange(fromDate, toDate);

        List<PaymentLine> lines = repository.paymentLines(
                garages, fromDate.atStartOfDay(), toDate.plusDays(1).atStartOfDay());

        TreeMap<LocalDate, List<PaymentLine>> byDay = lines.stream()
                .filter(l -> l.paidAt() != null)
                .collect(Collectors.groupingBy(l -> l.paidAt().toLocalDate(), TreeMap::new, Collectors.toList()));

        List<DailyCollectionsResponse.Day> days = new ArrayList<>();
        byDay.forEach((date, dayLines) -> days.add(DailyCollectionsResponse.Day.builder()
                .date(date)
                .paymentCount(dayLines.size())
                .collectedMinor(dayLines.stream().mapToLong(l -> minor(l.amount())).sum())
                .byMethod(methodTotalsFromLines(dayLines))
                .build()));

        return DailyCollectionsResponse.builder()
                .from(fromDate)
                .to(toDate)
                .currency(CURRENCY)
                .paymentCount(lines.size())
                .collectedMinor(lines.stream().mapToLong(l -> minor(l.amount())).sum())
                .byMethod(methodTotalsFromLines(lines))
                .days(days)
                .build();
    }

    // ------------------------------------------------------------------
    // Searches (existing row shapes, so the app reuses its models)
    // ------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public Page<PaymentResponse> transactions(Long garageId, boolean allGarages, LocalDate from, LocalDate to,
                                              PaymentMethod method, PaymentStatus invoicePaymentStatus,
                                              Long invoiceId, String query, int page, int size) {

        Set<Long> garages = resolveGarageIds(garageId, allGarages);
        LocalDate fromDate = from == null ? EARLIEST : from;
        LocalDate toDate = to == null ? LocalDate.now(clock) : to;
        if (toDate.isBefore(fromDate)) {
            throw new BusinessException("The end date must not be before the start date.");
        }

        Page<Payment> payments = repository.searchPayments(garages, fromDate.atStartOfDay(),
                toDate.plusDays(1).atStartOfDay(), method, invoicePaymentStatus, invoiceId, blankToNull(query),
                PageRequest.of(Math.max(page, 0), clampSize(size)));

        Map<Long, BigDecimal> paid = repository.paidTotals(
                payments.getContent().stream().map(p -> p.getInvoice().getId()).collect(Collectors.toSet()));
        Map<Long, String> names = repository.userNames(payments.getContent().stream()
                .map(Payment::getReceivedByUserId).filter(Objects::nonNull).collect(Collectors.toSet()));

        return payments.map(p -> toPaymentRow(p, paid.getOrDefault(p.getInvoice().getId(), BigDecimal.ZERO), names));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<FinanceInvoiceResponse> invoices(Long garageId, boolean allGarages, InvoiceStatus invoiceStatus,
                                                 PaymentStatus paymentStatus, boolean outstandingOnly,
                                                 LocalDate from, LocalDate to, String query, int page, int size) {

        Set<Long> garages = resolveGarageIds(garageId, allGarages);
        if (from != null && to != null && to.isBefore(from)) {
            throw new BusinessException("The end date must not be before the start date.");
        }

        Page<Invoice> invoices = repository.searchInvoices(garages, invoiceStatus, paymentStatus, outstandingOnly,
                from == null ? null : from.atStartOfDay(), to == null ? null : to.plusDays(1).atStartOfDay(),
                blankToNull(query), PageRequest.of(Math.max(page, 0), clampSize(size)));

        Map<Long, BigDecimal> paid = repository.paidTotals(
                invoices.getContent().stream().map(Invoice::getId).collect(Collectors.toSet()));

        return invoices.map(i -> toInvoiceRow(i, paid.getOrDefault(i.getId(), BigDecimal.ZERO)));
    }

    // ------------------------------------------------------------------
    // Test-mode settlements (delegated; never inside a read-only transaction, because the settlement module
    // creates any missing settlement rows from the payment ledger when it is read)
    // ------------------------------------------------------------------

    @Override
    public PlatformSettlementService.Status settlementStatus() {
        return settlementService.status();
    }

    @Override
    public Page<PlatformSettlementService.SettlementRow> settlements(Long garageId, int page, int size) {
        return settlementService.listForOwner(garageScope.principal(), garageId, page, size);
    }

    @Override
    public PlatformSettlementService.Totals settlementTotals(Long garageId) {
        return settlementService.totalsForOwner(garageScope.principal(), garageId);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** Same convention as the payment ledger reads: one accessible garage, or all of an OWNER's garages. */
    Set<Long> resolveGarageIds(Long garageId, boolean allGarages) {

        GarageUserPrincipal principal = garageScope.principal();

        if (garageId == null && allGarages && garageScope.hasRole(principal, RoleCode.OWNER)) {
            Set<Long> ids = garageScope.allowedGarageIds(principal);
            if (ids.isEmpty()) {
                throw new BusinessException("No active garages found for this owner.");
            }
            return ids;
        }

        return Set.of(garageScope.resolveGarageId(principal, garageId));
    }

    private List<OpenInvoice> openWithBalance(Set<Long> garages) {
        return repository.openInvoices(garages).stream().filter(o -> outstandingMinor(o) > 0).toList();
    }

    private record CreditPosition(long activeCount, long overdueCount, long overdueMinor, long dueTodayCount) {
    }

    private CreditPosition creditPosition(Set<Long> garages, List<OpenInvoice> open, LocalDate today) {
        Map<Long, LocalDate> due = creditDueDates(garages);
        Map<Long, OpenInvoice> openById = open.stream()
                .collect(Collectors.toMap(OpenInvoice::invoiceId, Function.identity(), (a, b) -> a));

        long overdueCount = 0;
        long overdueMinor = 0;
        long dueToday = 0;
        for (Map.Entry<Long, LocalDate> e : due.entrySet()) {
            OpenInvoice o = openById.get(e.getKey());
            if (o == null || e.getValue() == null) {
                continue; // fully paid (settles the credit) or no longer outstanding
            }
            if (e.getValue().isBefore(today)) {
                overdueCount++;
                overdueMinor += outstandingMinor(o);
            } else if (e.getValue().isEqual(today)) {
                dueToday++;
            }
        }
        return new CreditPosition(due.size(), overdueCount, overdueMinor, dueToday);
    }

    private Map<Long, LocalDate> creditDueDates(Set<Long> garages) {
        Map<Long, LocalDate> due = new HashMap<>();
        for (ActiveCredit c : repository.activeCredits(garages)) {
            due.merge(c.invoiceId(), c.dueDate(), (a, b) -> a == null ? b : (b == null || a.isBefore(b) ? a : b));
        }
        return due;
    }

    static long ageDays(OpenInvoice o, LocalDate today) {
        if (o.generatedAt() == null) {
            return 0;
        }
        return Math.max(0, ChronoUnit.DAYS.between(o.generatedAt().toLocalDate(), today));
    }

    static String bucketOf(long ageDays) {
        for (Object[] b : BUCKETS) {
            Integer upper = (Integer) b[2];
            if (upper == null || ageDays <= upper) {
                return (String) b[0];
            }
        }
        return (String) BUCKETS.get(BUCKETS.size() - 1)[0];
    }

    static long outstandingMinor(OpenInvoice o) {
        BigDecimal outstanding = nz(o.grandTotal()).subtract(nz(o.paid()));
        return Math.max(0, minor(outstanding));
    }

    private static List<AccountantMethodTotal> methodTotals(List<MethodRow> rows) {
        return rows.stream()
                .map(r -> AccountantMethodTotal.builder()
                        .method(r.method() == null ? PaymentMethod.UNSPECIFIED.name() : r.method().name())
                        .count(r.count())
                        .totalMinor(minor(r.total()))
                        .build())
                .sorted(Comparator.comparingLong(AccountantMethodTotal::getTotalMinor).reversed())
                .toList();
    }

    private static List<AccountantMethodTotal> methodTotalsFromLines(List<PaymentLine> lines) {
        Map<PaymentMethod, long[]> acc = new EnumMap<>(PaymentMethod.class);
        for (PaymentLine l : lines) {
            PaymentMethod m = l.method() == null ? PaymentMethod.UNSPECIFIED : l.method();
            long[] a = acc.computeIfAbsent(m, k -> new long[2]);
            a[0]++;
            a[1] += minor(l.amount());
        }
        return acc.entrySet().stream()
                .map(e -> AccountantMethodTotal.builder()
                        .method(e.getKey().name()).count(e.getValue()[0]).totalMinor(e.getValue()[1]).build())
                .sorted(Comparator.comparingLong(AccountantMethodTotal::getTotalMinor).reversed())
                .toList();
    }

    private static PaymentResponse toPaymentRow(Payment p, BigDecimal paidTotal, Map<Long, String> names) {
        Invoice invoice = p.getInvoice();
        JobCard jobCard = invoice.getEstimate().getJobCard();
        return PaymentResponse.builder()
                .id(p.getId())
                .receiptNumber(String.format("RCP-%06d", p.getId()))
                .invoiceId(invoice.getId())
                .invoiceNumber(invoice.getInvoiceNumber())
                .jobCardNumber(jobCard.getJobCardNumber())
                .customerName(jobCard.getCustomer() == null ? null : jobCard.getCustomer().getFullName())
                .vehicleRegistration(jobCard.getVehicle() == null ? null : jobCard.getVehicle().getRegistrationNumber())
                .garageName(jobCard.getGarage() == null ? null : jobCard.getGarage().getGarageName())
                .amount(p.getAmount())
                .method(p.getMethod().name())
                .reference(p.getReference())
                .receivedByUserId(p.getReceivedByUserId())
                .receivedByName(p.getReceivedByUserId() == null ? null : names.get(p.getReceivedByUserId()))
                .paidAt(p.getPaidAt())
                .status(p.getStatus() == null ? null : p.getStatus().name())
                .invoiceGrandTotal(invoice.getGrandTotal())
                .invoicePaidTotal(paidTotal)
                .invoiceOutstanding(invoice.getGrandTotal().subtract(paidTotal).max(BigDecimal.ZERO))
                .invoicePaymentStatus(invoice.getPaymentStatus().name())
                .build();
    }

    private static FinanceInvoiceResponse toInvoiceRow(Invoice i, BigDecimal paid) {
        JobCard jobCard = i.getEstimate().getJobCard();
        return FinanceInvoiceResponse.builder()
                .invoiceId(i.getId())
                .invoiceNumber(i.getInvoiceNumber())
                .jobCardNumber(jobCard.getJobCardNumber())
                .customerName(jobCard.getCustomer() == null ? null : jobCard.getCustomer().getFullName())
                .vehicleRegistration(jobCard.getVehicle() == null ? null : jobCard.getVehicle().getRegistrationNumber())
                .invoiceStatus(i.getInvoiceStatus().name())
                .paymentStatus(i.getPaymentStatus().name())
                .subtotal(i.getSubtotal())
                .discount(i.getDiscount())
                .gst(i.getGst())
                .grandTotal(i.getGrandTotal())
                .paidAmount(paid)
                .outstandingAmount(i.getGrandTotal().subtract(paid).max(BigDecimal.ZERO))
                .generatedAt(i.getGeneratedAt())
                .build();
    }

    private static void requireRange(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new BusinessException("The end date must not be before the start date.");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_RANGE_DAYS) {
            throw new BusinessException("Choose a period of at most " + MAX_RANGE_DAYS + " days.");
        }
    }

    static long minor(BigDecimal amount) {
        return nz(amount).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
