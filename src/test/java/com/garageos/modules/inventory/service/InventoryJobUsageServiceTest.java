package com.garageos.modules.inventory.service;

import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.inventory.JobUsageStatus;
import com.garageos.core.enums.inventory.ReturnCondition;
import com.garageos.core.enums.inventory.StockMovementType;
import com.garageos.core.enums.inventory.StockReferenceType;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.modules.inventory.dto.request.JobUsageRequest;
import com.garageos.modules.inventory.dto.request.JobUsageReturnRequest;
import com.garageos.modules.inventory.dto.response.JobUsageResponse;
import com.garageos.modules.inventory.dto.response.OutstandingUsageResponse;
import com.garageos.modules.inventory.entity.InventoryItem;
import com.garageos.modules.inventory.entity.InventoryJobUsage;
import com.garageos.modules.inventory.service.impl.InventoryJobUsageServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import static com.garageos.modules.inventory.service.InventoryFakes.GARAGE;
import static com.garageos.modules.inventory.service.InventoryFakes.OTHER_GARAGE;
import static com.garageos.modules.inventory.service.InventoryFakes.q;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

class InventoryJobUsageServiceTest {

    private InventoryFakes f;
    private InventoryJobUsageServiceImpl service;
    private InventoryItem oil;

    @BeforeEach
    void setUp() {
        f = new InventoryFakes();
        service = new InventoryJobUsageServiceImpl(f.usageRepository, f.itemRepository, f.jobCardLocks,
                f.jobCardRepository, f.userRepository, f.ledger, f.garageScope,
                new com.garageos.modules.inventory.service.impl.InventoryScopeResolver(f.garageScope));
        oil = f.item(1L, GARAGE, "10", 25_000L);
        f.jobCard(100L, GARAGE, "JC-100");
    }

    private JobUsageResponse use(String qty, String key) {
        JobUsageRequest r = new JobUsageRequest();
        r.setJobCardId(100L);
        r.setItemId(1L);
        r.setQuantity(new BigDecimal(qty));
        return service.record(r, key);
    }

    private JobUsageResponse giveBack(Long usageId, String qty, ReturnCondition condition, String key) {
        JobUsageReturnRequest r = new JobUsageReturnRequest();
        r.setQuantity(new BigDecimal(qty));
        r.setCondition(condition);
        return service.returnUsage(usageId, r, key);
    }

    // ---- three stock levels ----

    @Test
    void recordingUsageMovesAvailableToInProgress() {

        JobUsageResponse usage = use("3", null);

        assertThat(oil.getQuantity()).isEqualByComparingTo("7");
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("3");
        assertThat(usage.getStatus()).isEqualTo("IN_PROGRESS");
        assertThat(usage.getUnitCostSnapshotMinor()).isEqualTo(25_000L);
        assertThat(usage.getItemAvailableQuantity()).isEqualByComparingTo("7");

        assertThat(f.movements).singleElement().satisfies(m -> {
            assertThat(m.getType()).isEqualTo(StockMovementType.STOCK_OUT);
            assertThat(m.getReferenceType()).isEqualTo(StockReferenceType.JOB_USE);
            assertThat(m.getReferenceId()).isEqualTo(usage.getId());
            assertThat(m.getJobCardId()).isEqualTo(100L);
            assertThat(m.getQuantity()).isEqualByComparingTo("-3");
        });
    }

    @Test
    void invoiceConsumesInProgressAndCancelRevertsIt() {

        JobUsageResponse usage = use("3", null);

        assertThat(service.consumeForInvoice(100L, 900L)).isEqualTo(1);

        InventoryJobUsage row = f.usages.get(usage.getId());
        assertThat(row.getStatus()).isEqualTo(JobUsageStatus.CONSUMED);
        assertThat(row.getInvoiceId()).isEqualTo(900L);
        assertThat(oil.getQuantity()).isEqualByComparingTo("7");
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("0");

        assertThat(service.revertForInvoice(100L, 900L)).isEqualTo(1);

        assertThat(row.getStatus()).isEqualTo(JobUsageStatus.IN_PROGRESS);
        assertThat(row.getInvoiceId()).isNull();
        assertThat(row.getConsumedAt()).isNull();
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("3");
        assertThat(oil.getQuantity()).isEqualByComparingTo("7");
    }

    @Test
    void invoiceConsumptionIsExactlyOncePerInvoiceAndAReplacementConsumesAgainOnce() {

        use("3", null);

        assertThat(service.consumeForInvoice(100L, 900L)).isEqualTo(1);
        // Retried / duplicate generation call: nothing left in progress, nothing consumed twice.
        assertThat(service.consumeForInvoice(100L, 900L)).isZero();
        assertThat(service.consumeForInvoice(100L, 901L)).isZero();
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("0");

        // Cancelling a different (non-consuming) invoice changes nothing.
        assertThat(service.revertForInvoice(100L, 901L)).isZero();

        service.revertForInvoice(100L, 900L);
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("3");

        // Replacement invoice consumes the same net quantity once: net stock effect zero.
        assertThat(service.consumeForInvoice(100L, 902L)).isEqualTo(1);
        assertThat(service.consumeForInvoice(100L, 902L)).isZero();
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("0");
        assertThat(oil.getQuantity()).isEqualByComparingTo("7");
        assertThat(f.usages.values()).allSatisfy(u -> assertThat(u.getInvoiceId()).isEqualTo(902L));
    }

    @Test
    void invoiceConsumesOnlyTheNetQuantityAfterReturnsAndWastage() {

        JobUsageResponse usage = use("5", null);
        giveBack(usage.getId(), "1", ReturnCondition.UNUSED, null);
        giveBack(usage.getId(), "1", ReturnCondition.DAMAGED, null);

        service.consumeForInvoice(100L, 900L);

        InventoryJobUsage row = f.usages.get(usage.getId());
        assertThat(row.getStatus()).isEqualTo(JobUsageStatus.CONSUMED);
        assertThat(row.remaining()).isEqualByComparingTo("3");
        assertThat(oil.getQuantity()).isEqualByComparingTo("6");   // 10 - 5 + 1 unused
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("0");
    }

    // ---- no negative stock ----

    @Test
    void cannotUseMoreThanAvailable() {

        assertThatThrownBy(() -> use("11", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Insufficient stock");

        assertThat(oil.getQuantity()).isEqualByComparingTo("10");
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("0");
        assertThat(f.usages).isEmpty();
        assertThat(f.movements).isEmpty();
    }

    @Test
    void concurrentRequestsForTheLastUnitOnlyOneSucceeds() throws Exception {

        oil.setQuantity(q("1"));

        // Emulates the database row lock: findByIdAndGarageIdForUpdate blocks until the holder's "transaction"
        // (the service call) ends.
        ReentrantLock rowLock = new ReentrantLock();
        when(f.itemRepository.findByIdAndGarageIdForUpdate(anyLong(), anyLong())).thenAnswer(i -> {
            rowLock.lock();
            InventoryItem it = f.items.get((Long) i.getArgument(0));
            return java.util.Optional.ofNullable(it);
        });

        CountDownLatch start = new CountDownLatch(1);
        List<Throwable> failures = Collections.synchronizedList(new ArrayList<>());
        List<JobUsageResponse> successes = Collections.synchronizedList(new ArrayList<>());

        Runnable attempt = () -> {
            try {
                start.await();
                successes.add(use("1", null));
            } catch (Throwable t) {
                failures.add(t);
            } finally {
                while (rowLock.isHeldByCurrentThread()) {
                    rowLock.unlock();
                }
            }
        };

        Thread a = new Thread(attempt);
        Thread b = new Thread(attempt);
        a.start();
        b.start();
        start.countDown();
        a.join(TimeUnit.SECONDS.toMillis(10));
        b.join(TimeUnit.SECONDS.toMillis(10));

        assertThat(successes).hasSize(1);
        assertThat(failures).singleElement().isInstanceOf(BusinessException.class);
        assertThat(oil.getQuantity()).isEqualByComparingTo("0");
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("1");
        assertThat(f.usages).hasSize(1);
    }

    // ---- idempotency ----

    @Test
    void retryWithSameKeyNeverMovesStockTwice() {

        JobUsageResponse first = use("2", "key-1");
        JobUsageResponse retry = use("2", "key-1");

        assertThat(retry.getId()).isEqualTo(first.getId());
        assertThat(oil.getQuantity()).isEqualByComparingTo("8");
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("2");
        assertThat(f.movements).hasSize(1);
        assertThat(f.usages).hasSize(1);
    }

    @Test
    void retriedReturnWithSameKeyIsAppliedOnce() {

        JobUsageResponse usage = use("4", null);

        giveBack(usage.getId(), "1", ReturnCondition.UNUSED, "ret-1");
        giveBack(usage.getId(), "1", ReturnCondition.UNUSED, "ret-1");

        assertThat(f.usages.get(usage.getId()).getReturnedQty()).isEqualByComparingTo("1");
        assertThat(oil.getQuantity()).isEqualByComparingTo("7");
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("3");
    }

    // ---- returns ----

    @Test
    void unusedReturnGoesBackToAvailable() {

        JobUsageResponse usage = use("3", null);
        JobUsageResponse after = giveBack(usage.getId(), "3", ReturnCondition.UNUSED, null);

        assertThat(after.getStatus()).isEqualTo("RETURNED");
        assertThat(oil.getQuantity()).isEqualByComparingTo("10");
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("0");
        assertThat(f.movements).last().satisfies(m -> {
            assertThat(m.getType()).isEqualTo(StockMovementType.STOCK_IN);
            assertThat(m.getReferenceType()).isEqualTo(StockReferenceType.JOB_RETURN);
        });
    }

    @Test
    void damagedReturnIsWastageAndNeverReturnsToShelf() {

        JobUsageResponse usage = use("3", null);
        int movementsBefore = f.movements.size();

        JobUsageResponse after = giveBack(usage.getId(), "3", ReturnCondition.DAMAGED, null);

        assertThat(after.getStatus()).isEqualTo("WASTED");
        assertThat(after.getWastedQuantity()).isEqualByComparingTo("3");
        assertThat(oil.getQuantity()).isEqualByComparingTo("7");
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("0");
        assertThat(f.movements).hasSize(movementsBefore);
        assertThat(f.usages.get(usage.getId()).getWastedAt()).isNotNull();
    }

    @Test
    void cannotReturnMoreThanRemaining() {

        JobUsageResponse usage = use("3", null);
        giveBack(usage.getId(), "2", ReturnCondition.UNUSED, null);

        assertThatThrownBy(() -> giveBack(usage.getId(), "2", ReturnCondition.DAMAGED, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("at most 1");

        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("1");
    }

    @Test
    void cannotReturnAfterInvoice() {

        JobUsageResponse usage = use("3", null);
        service.consumeForInvoice(100L, 900L);

        assertThatThrownBy(() -> giveBack(usage.getId(), "1", ReturnCondition.UNUSED, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("invoiced");
    }

    // ---- job card rules / tenant scope ----

    @Test
    void cannotAddPartsToAnInvoicedJob() {

        f.invoiceCountByJob.put(100L, 1L);

        assertThatThrownBy(() -> use("1", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already been invoiced");
        assertThat(oil.getQuantity()).isEqualByComparingTo("10");
    }

    @Test
    void cannotAddPartsToAClosedJob() {

        f.jobCards.get(100L).setStatus(JobCardStatus.CANCELLED);

        assertThatThrownBy(() -> use("1", null)).isInstanceOf(BusinessException.class);
    }

    @Test
    void anotherGaragesJobCardIsNotFound() {

        f.jobCard(200L, OTHER_GARAGE, "JC-200");

        JobUsageRequest r = new JobUsageRequest();
        r.setJobCardId(200L);
        r.setItemId(1L);
        r.setQuantity(BigDecimal.ONE);

        assertThatThrownBy(() -> service.record(r, null)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(oil.getQuantity()).isEqualByComparingTo("10");
    }

    @Test
    void outstandingListsInProgressPartsWithoutChangingThem() {

        use("2", null);
        JobUsageResponse second = use("1", null);
        giveBack(second.getId(), "1", ReturnCondition.UNUSED, null);

        OutstandingUsageResponse outstanding = service.outstanding(100L, null);

        assertThat(outstanding.getCount()).isEqualTo(1);
        assertThat(outstanding.getTotalQuantity()).isEqualByComparingTo("2");
        assertThat(outstanding.getUsages()).singleElement()
                .satisfies(u -> assertThat(u.getStatus()).isEqualTo("IN_PROGRESS"));
        assertThat(oil.getInProgressQuantity()).isEqualByComparingTo("2");
    }

    @Test
    void inProgressOverviewListsOnlyTheCallersGaragesInProgressParts() {

        when(f.usageRepository.findByGarageIdInAndStatus(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.eq(JobUsageStatus.IN_PROGRESS)))
                .thenAnswer(i -> f.usages.values().stream()
                        .filter(u -> ((java.util.Collection<?>) i.getArgument(0)).contains(u.getGarageId())
                                && u.getStatus() == JobUsageStatus.IN_PROGRESS)
                        .toList());

        use("2", null);
        JobUsageResponse returned = use("1", null);
        giveBack(returned.getId(), "1", ReturnCondition.UNUSED, null);

        assertThat(service.inProgress(null, false)).singleElement()
                .satisfies(u -> assertThat(u.getJobCardNumber()).isEqualTo("JC-100"));

        assertThatThrownBy(() -> service.inProgress(null, true))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Only an owner");
    }
}
