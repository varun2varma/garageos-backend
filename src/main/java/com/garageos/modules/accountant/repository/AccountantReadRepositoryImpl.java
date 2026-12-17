package com.garageos.modules.accountant.repository;

import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.payment.PaymentMethod;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.payment.entity.Payment;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * JPQL implementation of {@link AccountantReadRepository}. Every query filters by the supplied garage ids; free
 * text is always bound as a parameter (never concatenated into the query).
 */
@Repository
public class AccountantReadRepositoryImpl implements AccountantReadRepository {

    private static final List<InvoiceStatus> OPEN_INVOICE = List.of(InvoiceStatus.GENERATED, InvoiceStatus.ACCEPTED);
    private static final List<PaymentStatus> OPEN_PAYMENT = List.of(PaymentStatus.PENDING, PaymentStatus.PARTIALLY_PAID);
    private static final Pattern RECEIPT = Pattern.compile("^RCP-?0*(\\d{1,18})$", Pattern.CASE_INSENSITIVE);

    @PersistenceContext
    private EntityManager em;

    // ------------------------------------------------------------------
    // Aggregates
    // ------------------------------------------------------------------

    @Override
    public CountAmount issuedInvoices(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to) {
        Object[] row = em.createQuery("""
                        SELECT COUNT(i), COALESCE(SUM(i.grandTotal), 0) FROM Invoice i
                        WHERE i.estimate.jobCard.garage.id IN :garageIds
                          AND i.invoiceStatus IN :issued
                          AND i.generatedAt >= :from AND i.generatedAt < :to
                        """, Object[].class)
                .setParameter("garageIds", garageIds)
                .setParameter("issued", ISSUED)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
        return new CountAmount(count(row[0]), dec(row[1]));
    }

    @Override
    public long draftInvoices(Collection<Long> garageIds) {
        return em.createQuery("""
                        SELECT COUNT(i) FROM Invoice i
                        WHERE i.estimate.jobCard.garage.id IN :garageIds
                          AND i.invoiceStatus = com.garageos.core.enums.InvoiceStatus.DRAFT
                        """, Long.class)
                .setParameter("garageIds", garageIds)
                .getSingleResult();
    }

    @Override
    public long cancelledInvoices(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to) {
        return em.createQuery("""
                        SELECT COUNT(i) FROM Invoice i
                        WHERE i.estimate.jobCard.garage.id IN :garageIds
                          AND i.invoiceStatus = com.garageos.core.enums.InvoiceStatus.CANCELLED
                          AND i.generatedAt >= :from AND i.generatedAt < :to
                        """, Long.class)
                .setParameter("garageIds", garageIds)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
    }

    @Override
    public List<MethodRow> paymentsByMethod(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to) {
        List<MethodRow> rows = new ArrayList<>();
        for (Object[] r : em.createQuery("""
                        SELECT p.method, COUNT(p), COALESCE(SUM(p.amount), 0) FROM Payment p
                        WHERE p.garageId IN :garageIds AND p.paidAt >= :from AND p.paidAt < :to
                        GROUP BY p.method
                        """, Object[].class)
                .setParameter("garageIds", garageIds)
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList()) {
            rows.add(new MethodRow((PaymentMethod) r[0], count(r[1]), dec(r[2])));
        }
        return rows;
    }

    @Override
    public List<PaymentLine> paymentLines(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to) {
        List<PaymentLine> rows = new ArrayList<>();
        for (Object[] r : em.createQuery("""
                        SELECT p.paidAt, p.method, p.amount FROM Payment p
                        WHERE p.garageId IN :garageIds AND p.paidAt >= :from AND p.paidAt < :to
                        ORDER BY p.paidAt
                        """, Object[].class)
                .setParameter("garageIds", garageIds)
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList()) {
            rows.add(new PaymentLine((LocalDateTime) r[0], (PaymentMethod) r[1], dec(r[2])));
        }
        return rows;
    }

    @Override
    public List<OpenInvoice> openInvoices(Collection<Long> garageIds) {
        List<OpenInvoice> rows = new ArrayList<>();
        for (Object[] r : em.createQuery("""
                        SELECT i.id, i.generatedAt, i.grandTotal, i.paymentStatus,
                               (SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.invoice.id = i.id)
                        FROM Invoice i
                        WHERE i.estimate.jobCard.garage.id IN :garageIds
                          AND i.invoiceStatus IN :openInvoice
                          AND i.paymentStatus IN :openPayment
                        """, Object[].class)
                .setParameter("garageIds", garageIds)
                .setParameter("openInvoice", OPEN_INVOICE)
                .setParameter("openPayment", OPEN_PAYMENT)
                .getResultList()) {
            rows.add(new OpenInvoice((Long) r[0], (LocalDateTime) r[1], dec(r[2]), dec(r[4]), (PaymentStatus) r[3]));
        }
        return rows;
    }

    @Override
    public List<ActiveCredit> activeCredits(Collection<Long> garageIds) {
        List<ActiveCredit> rows = new ArrayList<>();
        for (Object[] r : em.createQuery("""
                        SELECT a.invoiceId, a.dueDate FROM InvoiceCreditAuthorization a
                        WHERE a.garageId IN :garageIds
                          AND a.status = com.garageos.core.enums.CreditAuthorizationStatus.ACTIVE
                        """, Object[].class)
                .setParameter("garageIds", garageIds)
                .getResultList()) {
            rows.add(new ActiveCredit((Long) r[0], (LocalDate) r[1]));
        }
        return rows;
    }

    @Override
    public SnapshotTotals snapshotTotals(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to) {
        Object[] r = em.createQuery("""
                        SELECT COUNT(i), COALESCE(SUM(i.taxTotal), 0), COALESCE(SUM(i.cgstTotal), 0),
                               COALESCE(SUM(i.sgstTotal), 0), COALESCE(SUM(i.igstTotal), 0),
                               COALESCE(SUM(i.roundOff), 0), COALESCE(SUM(i.discount), 0),
                               COALESCE(SUM(i.grandTotal), 0),
                               COALESCE(SUM(CASE WHEN i.supplyType = com.garageos.core.enums.catalog.SupplyType.INTRA_STATE
                                                 THEN 1 ELSE 0 END), 0),
                               COALESCE(SUM(CASE WHEN i.supplyType = com.garageos.core.enums.catalog.SupplyType.INTER_STATE
                                                 THEN 1 ELSE 0 END), 0)
                        FROM Invoice i
                        WHERE i.estimate.jobCard.garage.id IN :garageIds
                          AND i.invoiceStatus IN :issued
                          AND i.taxSnapshot = true
                          AND i.generatedAt >= :from AND i.generatedAt < :to
                        """, Object[].class)
                .setParameter("garageIds", garageIds)
                .setParameter("issued", ISSUED)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
        return new SnapshotTotals(count(r[0]), dec(r[1]), dec(r[2]), dec(r[3]), dec(r[4]), dec(r[5]), dec(r[6]),
                dec(r[7]), count(r[8]), count(r[9]));
    }

    @Override
    public BigDecimal snapshotTaxableValue(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to) {
        Object value = em.createQuery("""
                        SELECT COALESCE(SUM(li.taxableValue), 0) FROM InvoiceItem li
                        WHERE li.invoice.estimate.jobCard.garage.id IN :garageIds
                          AND li.invoice.invoiceStatus IN :issued
                          AND li.invoice.taxSnapshot = true
                          AND li.invoice.generatedAt >= :from AND li.invoice.generatedAt < :to
                          AND li.taxableValue IS NOT NULL
                        """, Object.class)
                .setParameter("garageIds", garageIds)
                .setParameter("issued", ISSUED)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
        return dec(value);
    }

    @Override
    public List<RateRow> snapshotByRate(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to) {
        List<RateRow> rows = new ArrayList<>();
        for (Object[] r : em.createQuery("""
                        SELECT li.gstRatePercent, COUNT(li), COALESCE(SUM(li.taxableValue), 0),
                               COALESCE(SUM(li.cgstAmount), 0), COALESCE(SUM(li.sgstAmount), 0),
                               COALESCE(SUM(li.igstAmount), 0), COALESCE(SUM(li.taxAmount), 0)
                        FROM InvoiceItem li
                        WHERE li.invoice.estimate.jobCard.garage.id IN :garageIds
                          AND li.invoice.invoiceStatus IN :issued
                          AND li.invoice.taxSnapshot = true
                          AND li.invoice.generatedAt >= :from AND li.invoice.generatedAt < :to
                          AND li.taxableValue IS NOT NULL
                        GROUP BY li.gstRatePercent
                        ORDER BY li.gstRatePercent
                        """, Object[].class)
                .setParameter("garageIds", garageIds)
                .setParameter("issued", ISSUED)
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList()) {
            rows.add(new RateRow(r[0] == null ? null : dec(r[0]), count(r[1]), dec(r[2]), dec(r[3]), dec(r[4]),
                    dec(r[5]), dec(r[6])));
        }
        return rows;
    }

    @Override
    public LegacyTotals legacyTotals(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to) {
        Object[] r = em.createQuery("""
                        SELECT COUNT(i), COALESCE(SUM(i.subtotal), 0), COALESCE(SUM(i.discount), 0),
                               COALESCE(SUM(i.gst), 0), COALESCE(SUM(i.grandTotal), 0)
                        FROM Invoice i
                        WHERE i.estimate.jobCard.garage.id IN :garageIds
                          AND i.invoiceStatus IN :issued
                          AND i.taxSnapshot = false
                          AND i.generatedAt >= :from AND i.generatedAt < :to
                        """, Object[].class)
                .setParameter("garageIds", garageIds)
                .setParameter("issued", ISSUED)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
        return new LegacyTotals(count(r[0]), dec(r[1]), dec(r[2]), dec(r[3]), dec(r[4]));
    }

    // ------------------------------------------------------------------
    // Searches
    // ------------------------------------------------------------------

    @Override
    public Page<Payment> searchPayments(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to,
                                        PaymentMethod method, PaymentStatus invoicePaymentStatus, Long invoiceId,
                                        String query, Pageable pageable) {

        StringBuilder where = new StringBuilder(
                " WHERE p.garageId IN :garageIds AND p.paidAt >= :from AND p.paidAt < :to");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("garageIds", garageIds);
        params.put("from", from);
        params.put("to", to);

        if (method != null) {
            where.append(" AND p.method = :method");
            params.put("method", method);
        }
        if (invoicePaymentStatus != null) {
            where.append(" AND i.paymentStatus = :invoicePaymentStatus");
            params.put("invoicePaymentStatus", invoicePaymentStatus);
        }
        if (invoiceId != null) {
            where.append(" AND i.id = :invoiceId");
            params.put("invoiceId", invoiceId);
        }
        String like = like(query);
        if (like != null) {
            where.append(" AND (LOWER(i.invoiceNumber) LIKE :q OR LOWER(j.jobCardNumber) LIKE :q")
                    .append(" OR LOWER(c.firstName) LIKE :q OR LOWER(COALESCE(c.lastName, '')) LIKE :q")
                    .append(" OR LOWER(COALESCE(v.registrationNumber, '')) LIKE :q")
                    .append(" OR LOWER(COALESCE(p.reference, '')) LIKE :q");
            params.put("q", like);
            Matcher receipt = RECEIPT.matcher(query.trim());
            if (receipt.matches()) {
                where.append(" OR p.id = :receiptId");
                params.put("receiptId", Long.parseLong(receipt.group(1)));
            }
            where.append(")");
        }

        String joins = " JOIN p.invoice i JOIN i.estimate e JOIN e.jobCard j"
                + " LEFT JOIN j.customer c LEFT JOIN j.vehicle v";

        TypedQuery<Long> countQuery = em.createQuery("SELECT COUNT(p) FROM Payment p" + joins + where, Long.class);
        params.forEach(countQuery::setParameter);
        long total = countQuery.getSingleResult();

        TypedQuery<Payment> contentQuery = em.createQuery(
                "SELECT p FROM Payment p JOIN FETCH p.invoice i JOIN FETCH i.estimate e JOIN FETCH e.jobCard j"
                        + " LEFT JOIN FETCH j.customer c LEFT JOIN FETCH j.vehicle v LEFT JOIN FETCH j.garage g"
                        + where + " ORDER BY p.paidAt DESC, p.id DESC", Payment.class);
        params.forEach(contentQuery::setParameter);
        List<Payment> content = contentQuery
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();

        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public Page<Invoice> searchInvoices(Collection<Long> garageIds, InvoiceStatus invoiceStatus,
                                        PaymentStatus paymentStatus, boolean outstandingOnly, LocalDateTime from,
                                        LocalDateTime to, String query, Pageable pageable) {

        StringBuilder where = new StringBuilder(" WHERE j.garage.id IN :garageIds");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("garageIds", garageIds);

        if (invoiceStatus != null) {
            where.append(" AND i.invoiceStatus = :invoiceStatus");
            params.put("invoiceStatus", invoiceStatus);
        }
        if (paymentStatus != null) {
            where.append(" AND i.paymentStatus = :paymentStatus");
            params.put("paymentStatus", paymentStatus);
        }
        if (outstandingOnly) {
            where.append(" AND i.invoiceStatus IN :openInvoice AND i.paymentStatus IN :openPayment");
            params.put("openInvoice", OPEN_INVOICE);
            params.put("openPayment", OPEN_PAYMENT);
        }
        if (from != null) {
            where.append(" AND i.generatedAt >= :from");
            params.put("from", from);
        }
        if (to != null) {
            where.append(" AND i.generatedAt < :to");
            params.put("to", to);
        }
        String like = like(query);
        if (like != null) {
            where.append(" AND (LOWER(i.invoiceNumber) LIKE :q OR LOWER(j.jobCardNumber) LIKE :q")
                    .append(" OR LOWER(c.firstName) LIKE :q OR LOWER(COALESCE(c.lastName, '')) LIKE :q")
                    .append(" OR LOWER(COALESCE(v.registrationNumber, '')) LIKE :q)");
            params.put("q", like);
        }

        String joins = " JOIN i.estimate e JOIN e.jobCard j LEFT JOIN j.customer c LEFT JOIN j.vehicle v";

        TypedQuery<Long> countQuery = em.createQuery("SELECT COUNT(i) FROM Invoice i" + joins + where, Long.class);
        params.forEach(countQuery::setParameter);
        long total = countQuery.getSingleResult();

        TypedQuery<Invoice> contentQuery = em.createQuery(
                "SELECT i FROM Invoice i JOIN FETCH i.estimate e JOIN FETCH e.jobCard j"
                        + " LEFT JOIN FETCH j.customer c LEFT JOIN FETCH j.vehicle v"
                        + where + " ORDER BY i.id DESC", Invoice.class);
        params.forEach(contentQuery::setParameter);
        List<Invoice> content = contentQuery
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();

        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public List<Invoice> invoicesByIds(Collection<Long> garageIds, Collection<Long> invoiceIds) {
        if (invoiceIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery("""
                        SELECT i FROM Invoice i JOIN FETCH i.estimate e JOIN FETCH e.jobCard j
                        LEFT JOIN FETCH j.customer c LEFT JOIN FETCH j.vehicle v
                        WHERE i.id IN :ids AND j.garage.id IN :garageIds
                        """, Invoice.class)
                .setParameter("ids", new HashSet<>(invoiceIds))
                .setParameter("garageIds", garageIds)
                .getResultList();
    }

    @Override
    public Map<Long, BigDecimal> paidTotals(Collection<Long> invoiceIds) {
        Map<Long, BigDecimal> out = new HashMap<>();
        if (invoiceIds.isEmpty()) {
            return out;
        }
        for (Object[] r : em.createQuery("""
                        SELECT p.invoice.id, SUM(p.amount) FROM Payment p
                        WHERE p.invoice.id IN :ids GROUP BY p.invoice.id
                        """, Object[].class)
                .setParameter("ids", new HashSet<>(invoiceIds))
                .getResultList()) {
            out.put((Long) r[0], dec(r[1]));
        }
        return out;
    }

    @Override
    public Map<Long, String> userNames(Collection<Long> userIds) {
        Map<Long, String> out = new HashMap<>();
        if (userIds.isEmpty()) {
            return out;
        }
        for (Object[] r : em.createQuery("SELECT u.id, u.firstName, u.lastName FROM User u WHERE u.id IN :ids",
                        Object[].class)
                .setParameter("ids", new HashSet<>(userIds))
                .getResultList()) {
            String first = r[1] == null ? "" : String.valueOf(r[1]);
            String last = r[2] == null ? "" : String.valueOf(r[2]);
            out.put((Long) r[0], last.isBlank() ? first : first + " " + last);
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** "%text%" lower-cased with LIKE wildcards escaped out, or null for a blank query. */
    static String like(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }
        String cleaned = query.trim().toLowerCase(Locale.ROOT).replace("%", "").replace("_", "");
        if (cleaned.isEmpty()) {
            return null;
        }
        return "%" + (cleaned.length() > 60 ? cleaned.substring(0, 60) : cleaned) + "%";
    }

    private static long count(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private static BigDecimal dec(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal b) {
            return b;
        }
        return new BigDecimal(value.toString());
    }
}
