package com.garageos.modules.settlement.service;

import com.garageos.core.enums.audit.AuditEventType;
import com.garageos.core.enums.payment.PaymentRecordStatus;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.audit.service.AuditService;
import com.garageos.modules.bankaccount.entity.GarageBankAccount;
import com.garageos.modules.bankaccount.repository.GarageBankAccountRepository;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.payment.entity.Payment;
import com.garageos.modules.settlement.entity.PlatformPayout;
import com.garageos.modules.settlement.entity.PlatformSettlement;
import com.garageos.modules.settlement.entity.SettlementStatus;
import com.garageos.modules.settlement.repository.PlatformPayoutRepository;
import com.garageos.modules.settlement.repository.PlatformSettlementRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * TEST-MODE platform settlement: payment recorded -> 0.5% platform fee -> SIMULATED transfer of the net amount to
 * the garage's registered bank account. No real money is ever moved by this module, and it is off unless the server
 * is started with {@code GARAGEST_SETTLEMENT_MODE=SIMULATED}; while off every endpoint refuses with a clear message.
 *
 * <p>Settlements are created by the server from the existing payment ledger (one per COMPLETED {@link Payment} row,
 * enforced by a unique constraint), the first time a settlement list or total is read. The two existing payment
 * paths (staff {@code POST /payments} and the legacy/customer "mark as paid") are therefore not modified at all.
 * Amounts are computed here, never taken from the client, and never rewritten once stored.
 */
@Service
public class PlatformSettlementService {

    public static final String MODE_SIMULATED = "SIMULATED";
    public static final String PAYOUT_SIMULATED_TRANSFERRED = "SIMULATED_TRANSFERRED";
    static final String DISABLED_MESSAGE = "Test-mode settlement is not enabled on this server.";

    private final EntityManager em;
    private final PlatformSettlementRepository settlements;
    private final PlatformPayoutRepository payouts;
    private final GarageBankAccountRepository bankAccounts;
    private final GarageScope garageScope;
    private final String mode;
    private final int feeRateBps;

    @Autowired(required = false)
    private AuditService auditService;

    @Autowired(required = false)
    private PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private com.garageos.core.ratelimit.RateLimitService rateLimitService;

    public PlatformSettlementService(
            EntityManager em,
            PlatformSettlementRepository settlements,
            PlatformPayoutRepository payouts,
            GarageBankAccountRepository bankAccounts,
            GarageScope garageScope,
            @Value("${garagest.settlement.mode:DISABLED}") String mode,
            @Value("${garagest.settlement.fee-rate-bps:50}") int feeRateBps) {
        this.em = em;
        this.settlements = settlements;
        this.payouts = payouts;
        this.bankAccounts = bankAccounts;
        this.garageScope = garageScope;
        this.mode = mode == null ? "DISABLED" : mode.trim().toUpperCase();
        this.feeRateBps = feeRateBps;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Response shapes
    // ---------------------------------------------------------------------------------------------------------------

    public record Status(boolean enabled, String mode, int feeRateBps, String note) {
    }

    public record PayoutView(Long id, long amountMinor, String status, String executionMode, String bankHolderName,
                             String bankName, String bankIfsc, String bankAccountMasked, String bankVerification,
                             Long initiatedByUserId, LocalDateTime transferredAt) {
    }

    public record SettlementRow(Long id, Long paymentId, Long invoiceId, String invoiceNumber, Long garageId,
                                String garageName, String currency, long grossAmountMinor, int feeRateBps,
                                long feeBaseMinor, long platformFeeMinor, long netPayableMinor, String status,
                                String executionMode, LocalDateTime paidAt, PayoutView payout) {
    }

    public record Totals(boolean testMode, long settlements, long grossAmountMinor, long platformFeeMinor,
                         long netPayableMinor, long readyCount, long readyNetMinor, long transferredCount,
                         long transferredNetMinor) {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Public operations
    // ---------------------------------------------------------------------------------------------------------------

    public Status status() {
        boolean enabled = isEnabled();
        return new Status(enabled, enabled ? MODE_SIMULATED : "DISABLED", feeRateBps,
                enabled ? "Test mode: no real money is moved."
                        : "Not enabled on this server (GARAGEST_SETTLEMENT_MODE is not SIMULATED).");
    }

    /** SUPER_ADMIN: every settlement on the platform, newest payment first. */
    @Transactional
    public Page<SettlementRow> listForPlatform(SettlementStatus status, Long garageId, int page, int size) {
        requireEnabled();
        syncFromPayments(null);
        return toRows(settlements.search(status, garageId, PageRequest.of(Math.max(page, 0), clamp(size))));
    }

    @Transactional
    public Totals totalsForPlatform(Long garageId) {
        requireEnabled();
        syncFromPayments(null);
        return toTotals(settlements.totalsByStatus(garageId));
    }

    /** OWNER: settlements for the garages the owner may see (one garage when {@code garageId} is given). */
    @Transactional
    public Page<SettlementRow> listForOwner(GarageUserPrincipal principal, Long garageId, int page, int size) {
        requireEnabled();
        Set<Long> garages = ownerGarages(principal, garageId);
        if (garages.isEmpty()) {
            return Page.empty(PageRequest.of(Math.max(page, 0), clamp(size)));
        }
        syncFromPayments(garages);
        return toRows(settlements.findForGarages(garages, PageRequest.of(Math.max(page, 0), clamp(size))));
    }

    @Transactional
    public Totals totalsForOwner(GarageUserPrincipal principal, Long garageId) {
        requireEnabled();
        Set<Long> garages = ownerGarages(principal, garageId);
        if (garages.isEmpty()) {
            return toTotals(List.of());
        }
        syncFromPayments(garages);
        return toTotals(settlements.totalsByStatusForGarages(garages));
    }

    /**
     * SUPER_ADMIN: record a SIMULATED transfer of the settlement's net amount to the garage's current registered bank
     * account. Requires the administrator's own password (step-up), refuses a settlement already transferred, and
     * refuses when the garage has no registered account. Audited without the account number.
     */
    @Transactional
    public SettlementRow simulateTransfer(Long settlementId, String password, Long actorId) {
        requireEnabled();
        requireReauthentication(actorId, password, settlementId);

        PlatformSettlement settlement = em.find(PlatformSettlement.class, settlementId, LockModeType.PESSIMISTIC_WRITE);
        if (settlement == null) {
            throw new ResourceNotFoundException("Settlement not found.");
        }
        if (settlement.getStatus() == SettlementStatus.SIMULATED_TRANSFERRED || payouts.existsBySettlementId(settlementId)) {
            throw new BusinessException("This settlement has already been transferred.");
        }

        GarageBankAccount account = bankAccounts.findByGarageIdAndCurrentTrue(settlement.getGarageId())
                .orElseThrow(() -> new BusinessException(
                        "This garage has no registered bank account. Ask the owner to add one before transferring."));

        PlatformPayout payout = new PlatformPayout();
        payout.setSettlementId(settlement.getId());
        payout.setGarageId(settlement.getGarageId());
        payout.setAmountMinor(settlement.getNetPayableMinor());
        payout.setCurrency(settlement.getCurrency());
        payout.setExecutionMode(MODE_SIMULATED);
        payout.setStatus(PAYOUT_SIMULATED_TRANSFERRED);
        payout.setBankAccountId(account.getId());
        payout.setBankHolderName(account.getAccountHolderName());
        payout.setBankName(account.getBankName());
        payout.setBankIfsc(account.getIfsc());
        payout.setBankAccountLast4(account.getAccountNumberLast4());
        payout.setBankVerification(account.getVerificationStatus() == null
                ? "UNKNOWN" : account.getVerificationStatus().name());
        payout.setInitiatedByUserId(actorId);
        payout.setTransferredAt(LocalDateTime.now());
        payouts.save(payout);

        settlement.setStatus(SettlementStatus.SIMULATED_TRANSFERRED);
        settlements.save(settlement);

        if (auditService != null) {
            Map<String, Object> meta = new HashMap<>();
            meta.put("executionMode", MODE_SIMULATED);
            meta.put("netPayableMinor", settlement.getNetPayableMinor());
            meta.put("platformFeeMinor", settlement.getPlatformFeeMinor());
            meta.put("bankAccountId", account.getId());
            meta.put("actorUserId", String.valueOf(actorId));
            auditService.record(AuditEventType.PLATFORM_SETTLEMENT_SIMULATED_TRANSFER, "PlatformSettlement",
                    settlement.getId(), settlement.getGarageId(), meta);
        }

        return toRows(new org.springframework.data.domain.PageImpl<>(List.of(settlement))).getContent().get(0);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Settlement creation from the payment ledger
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Creates the missing settlement for every COMPLETED payment (optionally only for {@code garageIds}). Idempotent:
     * the unique payment_id constraint means a concurrent duplicate insert fails and is skipped.
     */
    void syncFromPayments(Collection<Long> garageIds) {
        String jpql = "select p from Payment p where p.status = :completed"
                + (garageIds == null ? "" : " and p.garageId in :garageIds")
                + " and not exists (select s.id from PlatformSettlement s where s.paymentId = p.id)";
        var query = em.createQuery(jpql, Payment.class).setParameter("completed", PaymentRecordStatus.COMPLETED);
        if (garageIds != null) {
            query.setParameter("garageIds", garageIds);
        }
        for (Payment payment : query.getResultList()) {
            if (settlements.existsByPaymentId(payment.getId())) {
                continue;
            }
            try {
                settlements.saveAndFlush(newSettlement(payment));
            } catch (DataIntegrityViolationException alreadyCreated) {
                // Another request created it first; the unique constraint kept it to one.
            }
        }
    }

    PlatformSettlement newSettlement(Payment payment) {
        long gross = SettlementFeeCalculator.toMinor(payment.getAmount());
        long fee = SettlementFeeCalculator.fee(gross, feeRateBps);

        PlatformSettlement s = new PlatformSettlement();
        s.setPaymentId(payment.getId());
        s.setInvoiceId(payment.getInvoice().getId());
        s.setGarageId(payment.getGarageId());
        s.setCurrency("INR");
        s.setGrossAmountMinor(gross);
        s.setFeeRateBps(feeRateBps);
        s.setFeeBaseMinor(gross);
        s.setPlatformFeeMinor(fee);
        s.setNetPayableMinor(gross - fee);
        s.setStatus(SettlementStatus.SETTLEMENT_READY);
        s.setExecutionMode(MODE_SIMULATED);
        s.setPaidAt(payment.getPaidAt() == null ? LocalDateTime.now() : payment.getPaidAt());
        return s;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------------------------

    boolean isEnabled() {
        return MODE_SIMULATED.equals(mode);
    }

    private void requireEnabled() {
        if (!isEnabled()) {
            throw new BusinessException(DISABLED_MESSAGE);
        }
    }

    private Set<Long> ownerGarages(GarageUserPrincipal principal, Long garageId) {
        Set<Long> allowed = garageScope.allowedGarageIds(principal);
        if (garageId == null) {
            return allowed;
        }
        if (!allowed.contains(garageId)) {
            throw new ResourceNotFoundException("Garage not found.");
        }
        return Set.of(garageId);
    }

    private void requireReauthentication(Long actorId, String password, Long settlementId) {
        if (rateLimitService != null && actorId != null) {
            rateLimitService.require("admin-stepup-user", "user:" + actorId);
        }
        com.garageos.modules.identity.entity.User actor =
                actorId == null ? null : em.find(com.garageos.modules.identity.entity.User.class, actorId);
        boolean ok = actor != null && passwordEncoder != null && password != null && !password.isBlank()
                && passwordEncoder.matches(password, actor.getPasswordHash());
        if (!ok) {
            if (auditService != null) {
                auditService.record(AuditEventType.PLATFORM_SETTLEMENT_TRANSFER_REFUSED, "PlatformSettlement",
                        settlementId, null, Map.of("reason", "REAUTHENTICATION_FAILED",
                                "actorUserId", String.valueOf(actorId)));
            }
            throw new BusinessException("Re-authentication failed. Enter your current password to continue.");
        }
    }

    private Page<SettlementRow> toRows(Page<PlatformSettlement> page) {
        List<PlatformSettlement> content = page.getContent();
        if (content.isEmpty()) {
            return page.map(s -> null);
        }
        Map<Long, String> invoiceNumbers = lookup(Invoice.class, "invoiceNumber",
                content.stream().map(PlatformSettlement::getInvoiceId).collect(Collectors.toSet()));
        Map<Long, String> garageNames = lookup(Garage.class, "garageName",
                content.stream().map(PlatformSettlement::getGarageId).collect(Collectors.toSet()));
        Map<Long, PlatformPayout> payoutBySettlement = payouts
                .findBySettlementIdIn(content.stream().map(PlatformSettlement::getId).toList())
                .stream().collect(Collectors.toMap(PlatformPayout::getSettlementId, Function.identity(), (a, b) -> a));

        return page.map(s -> {
            PlatformPayout p = payoutBySettlement.get(s.getId());
            PayoutView payout = p == null ? null : new PayoutView(p.getId(), p.getAmountMinor(), p.getStatus(),
                    p.getExecutionMode(), p.getBankHolderName(), p.getBankName(), p.getBankIfsc(),
                    "XXXXXX" + p.getBankAccountLast4(), p.getBankVerification(), p.getInitiatedByUserId(),
                    p.getTransferredAt());
            return new SettlementRow(s.getId(), s.getPaymentId(), s.getInvoiceId(), invoiceNumbers.get(s.getInvoiceId()),
                    s.getGarageId(), garageNames.get(s.getGarageId()), s.getCurrency(), s.getGrossAmountMinor(),
                    s.getFeeRateBps(), s.getFeeBaseMinor(), s.getPlatformFeeMinor(), s.getNetPayableMinor(),
                    s.getStatus().name(), s.getExecutionMode(), s.getPaidAt(), payout);
        });
    }

    private Map<Long, String> lookup(Class<?> entity, String field, Set<Long> ids) {
        Map<Long, String> out = new HashMap<>();
        if (ids.isEmpty()) {
            return out;
        }
        String jpql = "select e.id, e." + field + " from " + entity.getSimpleName() + " e where e.id in :ids";
        for (Object[] row : em.createQuery(jpql, Object[].class).setParameter("ids", ids).getResultList()) {
            out.put((Long) row[0], row[1] == null ? null : String.valueOf(row[1]));
        }
        return out;
    }

    static Totals toTotals(List<Object[]> rows) {
        long count = 0;
        long gross = 0;
        long fee = 0;
        long net = 0;
        long readyCount = 0;
        long readyNet = 0;
        long transferredCount = 0;
        long transferredNet = 0;
        for (Object[] r : rows) {
            SettlementStatus status = (SettlementStatus) r[0];
            long c = ((Number) r[1]).longValue();
            long g = ((Number) r[2]).longValue();
            long f = ((Number) r[3]).longValue();
            long n = ((Number) r[4]).longValue();
            count += c;
            gross += g;
            fee += f;
            net += n;
            if (status == SettlementStatus.SETTLEMENT_READY) {
                readyCount += c;
                readyNet += n;
            } else if (status == SettlementStatus.SIMULATED_TRANSFERRED) {
                transferredCount += c;
                transferredNet += n;
            }
        }
        return new Totals(true, count, gross, fee, net, readyCount, readyNet, transferredCount, transferredNet);
    }

    private static int clamp(int size) {
        return Math.min(Math.max(size, 1), 100);
    }
}
