package com.garageos.modules.settlement.service;

import com.garageos.core.enums.audit.AuditEventType;
import com.garageos.core.enums.bankaccount.BankAccountVerificationStatus;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.audit.service.AuditService;
import com.garageos.modules.bankaccount.entity.GarageBankAccount;
import com.garageos.modules.bankaccount.repository.GarageBankAccountRepository;
import com.garageos.modules.identity.entity.User;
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
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlatformSettlementServiceTest {

    @Mock private EntityManager em;
    @Mock private PlatformSettlementRepository settlements;
    @Mock private PlatformPayoutRepository payouts;
    @Mock private GarageBankAccountRepository bankAccounts;
    @Mock private GarageScope garageScope;
    @Mock private AuditService auditService;
    @Mock private PasswordEncoder passwordEncoder;

    private PlatformSettlementService service;

    private PlatformSettlementService build(String mode) {
        PlatformSettlementService s = new PlatformSettlementService(em, settlements, payouts, bankAccounts, garageScope,
                mode, 50);
        ReflectionTestUtils.setField(s, "auditService", auditService);
        ReflectionTestUtils.setField(s, "passwordEncoder", passwordEncoder);
        return s;
    }

    @BeforeEach
    void setUp() {
        service = build("SIMULATED");
        User admin = new User();
        ReflectionTestUtils.setField(admin, "passwordHash", "hash");
        when(em.find(User.class, 1L)).thenReturn(admin);
        when(passwordEncoder.matches("right", "hash")).thenReturn(true);
        when(payouts.findBySettlementIdIn(any())).thenReturn(List.of());
        @SuppressWarnings("unchecked")
        TypedQuery<Object[]> lookup = mock(TypedQuery.class);
        when(em.createQuery(anyString(), eq(Object[].class))).thenReturn(lookup);
        when(lookup.setParameter(anyString(), any())).thenReturn(lookup);
        when(lookup.getResultList()).thenReturn(List.of());
    }

    private PlatformSettlement ready(long id, long garageId) {
        PlatformSettlement s = new PlatformSettlement();
        ReflectionTestUtils.setField(s, "id", id);
        s.setGarageId(garageId);
        s.setInvoiceId(7L);
        s.setPaymentId(70L);
        s.setGrossAmountMinor(1_000_000L);
        s.setFeeRateBps(50);
        s.setFeeBaseMinor(1_000_000L);
        s.setPlatformFeeMinor(5_000L);
        s.setNetPayableMinor(995_000L);
        s.setStatus(SettlementStatus.SETTLEMENT_READY);
        s.setExecutionMode("SIMULATED");
        s.setPaidAt(LocalDateTime.now());
        return s;
    }

    private GarageBankAccount account() {
        GarageBankAccount a = new GarageBankAccount();
        ReflectionTestUtils.setField(a, "id", 55L);
        ReflectionTestUtils.setField(a, "accountHolderName", "Varun Motors");
        ReflectionTestUtils.setField(a, "bankName", "HDFC Bank");
        ReflectionTestUtils.setField(a, "ifsc", "HDFC0001234");
        ReflectionTestUtils.setField(a, "accountNumberLast4", "9012");
        ReflectionTestUtils.setField(a, "verificationStatus", BankAccountVerificationStatus.values()[0]);
        return a;
    }

    @Test
    void everythingIsRefusedWhileTheModuleIsOff() {
        PlatformSettlementService off = build("DISABLED");
        assertThat(off.status().enabled()).isFalse();
        assertThatThrownBy(() -> off.listForPlatform(null, null, 0, 20))
                .isInstanceOf(BusinessException.class).hasMessageContaining("not enabled");
        assertThatThrownBy(() -> off.simulateTransfer(3L, "right", 1L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("not enabled");
        verify(payouts, never()).save(any());
    }

    @Test
    void aNewSettlementTakesHalfAPercentAndFeePlusNetEqualsGross() {
        Payment payment = new Payment();
        ReflectionTestUtils.setField(payment, "id", 70L);
        Invoice invoice = new Invoice();
        ReflectionTestUtils.setField(invoice, "id", 7L);
        payment.setInvoice(invoice);
        payment.setGarageId(4L);
        payment.setAmount(new BigDecimal("8742.50"));
        payment.setPaidAt(LocalDateTime.of(2026, 12, 17, 10, 0));

        PlatformSettlement s = service.newSettlement(payment);

        assertThat(s.getGrossAmountMinor()).isEqualTo(874_250L);
        assertThat(s.getPlatformFeeMinor()).isEqualTo(4_371L);
        assertThat(s.getNetPayableMinor()).isEqualTo(869_879L);
        assertThat(s.getPlatformFeeMinor() + s.getNetPayableMinor()).isEqualTo(s.getGrossAmountMinor());
        assertThat(s.getStatus()).isEqualTo(SettlementStatus.SETTLEMENT_READY);
        assertThat(s.getExecutionMode()).isEqualTo("SIMULATED");
        assertThat(s.getGarageId()).isEqualTo(4L);
    }

    @Test
    void wrongPasswordIsRefusedAndAuditedWithoutTouchingTheSettlement() {
        assertThatThrownBy(() -> service.simulateTransfer(3L, "wrong", 1L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Re-authentication failed");
        verify(auditService).record(eq(AuditEventType.PLATFORM_SETTLEMENT_TRANSFER_REFUSED), eq("PlatformSettlement"),
                eq(3L), eq(null), anyMap());
        verify(em, never()).find(eq(PlatformSettlement.class), any(), any(LockModeType.class));
        verify(payouts, never()).save(any());
    }

    @Test
    void anAlreadyTransferredSettlementCannotBeTransferredAgain() {
        PlatformSettlement s = ready(3L, 4L);
        s.setStatus(SettlementStatus.SIMULATED_TRANSFERRED);
        when(em.find(PlatformSettlement.class, 3L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(s);

        assertThatThrownBy(() -> service.simulateTransfer(3L, "right", 1L))
                .isInstanceOf(BusinessException.class).hasMessage("This settlement has already been transferred.");
        verify(payouts, never()).save(any());
    }

    @Test
    void aGarageWithoutABankAccountCannotBePaidOut() {
        when(em.find(PlatformSettlement.class, 3L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(ready(3L, 4L));
        when(bankAccounts.findByGarageIdAndCurrentTrue(4L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.simulateTransfer(3L, "right", 1L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("no registered bank account");
        verify(payouts, never()).save(any());
    }

    @Test
    void aSimulatedTransferRecordsAMaskedPayoutOfTheNetAmountAndAuditsWithoutTheAccountNumber() {
        PlatformSettlement s = ready(3L, 4L);
        when(em.find(PlatformSettlement.class, 3L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(s);
        when(bankAccounts.findByGarageIdAndCurrentTrue(4L)).thenReturn(Optional.of(account()));

        service.simulateTransfer(3L, "right", 1L);

        ArgumentCaptor<PlatformPayout> payout = ArgumentCaptor.forClass(PlatformPayout.class);
        verify(payouts).save(payout.capture());
        assertThat(payout.getValue().getAmountMinor()).isEqualTo(995_000L);
        assertThat(payout.getValue().getExecutionMode()).isEqualTo("SIMULATED");
        assertThat(payout.getValue().getStatus()).isEqualTo("SIMULATED_TRANSFERRED");
        assertThat(payout.getValue().getBankAccountLast4()).isEqualTo("9012");
        assertThat(payout.getValue().getBankIfsc()).isEqualTo("HDFC0001234");
        assertThat(payout.getValue().getInitiatedByUserId()).isEqualTo(1L);
        assertThat(s.getStatus()).isEqualTo(SettlementStatus.SIMULATED_TRANSFERRED);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> meta = ArgumentCaptor.forClass(Map.class);
        verify(auditService).record(eq(AuditEventType.PLATFORM_SETTLEMENT_SIMULATED_TRANSFER), eq("PlatformSettlement"),
                eq(3L), eq(4L), meta.capture());
        assertThat(meta.getValue().toString()).doesNotContain("9012");
    }

    @Test
    void anOwnerCannotReadAnotherGaragesSettlements() {
        GarageUserPrincipal owner = mock(GarageUserPrincipal.class);
        when(garageScope.allowedGarageIds(owner)).thenReturn(Set.of(4L));

        assertThatThrownBy(() -> service.listForOwner(owner, 9L, 0, 20))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void totalsSplitReadyAndTransferred() {
        PlatformSettlementService.Totals t = PlatformSettlementService.toTotals(List.of(
                new Object[] {SettlementStatus.SETTLEMENT_READY, 2L, 2_000_000L, 10_000L, 1_990_000L},
                new Object[] {SettlementStatus.SIMULATED_TRANSFERRED, 1L, 1_000_000L, 5_000L, 995_000L}));

        assertThat(t.settlements()).isEqualTo(3);
        assertThat(t.platformFeeMinor()).isEqualTo(15_000L);
        assertThat(t.readyNetMinor()).isEqualTo(1_990_000L);
        assertThat(t.transferredNetMinor()).isEqualTo(995_000L);
        assertThat(t.testMode()).isTrue();
    }
}
