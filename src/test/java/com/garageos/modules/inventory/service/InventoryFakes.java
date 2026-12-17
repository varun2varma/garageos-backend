package com.garageos.modules.inventory.service;

import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.identity.UserStatus;
import com.garageos.core.enums.inventory.JobUsageStatus;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.inventory.entity.InventoryIdempotencyKey;
import com.garageos.modules.inventory.entity.InventoryItem;
import com.garageos.modules.inventory.entity.InventoryJobUsage;
import com.garageos.modules.inventory.entity.StockMovement;
import com.garageos.modules.inventory.repository.InventoryIdempotencyKeyRepository;
import com.garageos.modules.inventory.repository.InventoryItemRepository;
import com.garageos.modules.inventory.repository.InventoryJobCardRepository;
import com.garageos.modules.inventory.repository.InventoryJobUsageRepository;
import com.garageos.modules.inventory.repository.StockMovementRepository;
import com.garageos.modules.inventory.service.impl.InventoryStockLedger;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

/**
 * In-memory stand-ins for the inventory repositories (Mockito answers over maps), so the services can be exercised
 * end to end without a database. Thread-safe enough for the concurrent last-unit test.
 */
final class InventoryFakes {

    static final long GARAGE = 10L;
    static final long OTHER_GARAGE = 20L;

    final Map<Long, InventoryItem> items = new ConcurrentHashMap<>();
    final Map<Long, InventoryJobUsage> usages = new ConcurrentHashMap<>();
    final Map<Long, JobCard> jobCards = new ConcurrentHashMap<>();
    final Map<Long, Long> invoiceCountByJob = new ConcurrentHashMap<>();
    final List<StockMovement> movements = new CopyOnWriteArrayList<>();
    final List<InventoryIdempotencyKey> keys = new CopyOnWriteArrayList<>();

    final AtomicLong ids = new AtomicLong(1000);

    final InventoryItemRepository itemRepository = mock(InventoryItemRepository.class);
    final StockMovementRepository movementRepository = mock(StockMovementRepository.class);
    final InventoryIdempotencyKeyRepository idempotencyRepository = mock(InventoryIdempotencyKeyRepository.class);
    final InventoryJobUsageRepository usageRepository = mock(InventoryJobUsageRepository.class);
    final InventoryJobCardRepository jobCardLocks = mock(InventoryJobCardRepository.class);
    final JobCardRepository jobCardRepository = mock(JobCardRepository.class);
    final UserRepository userRepository = mock(UserRepository.class);
    final GarageScope garageScope = mock(GarageScope.class);

    final InventoryStockLedger ledger = new InventoryStockLedger(itemRepository, movementRepository, idempotencyRepository);

    GarageUserPrincipal principal = principal(1L, GARAGE, "TECHNICIAN");

    InventoryFakes() {

        lenient().when(garageScope.principal()).thenAnswer(i -> principal);
        lenient().when(garageScope.allowedGarageIds(any()))
                .thenAnswer(i -> Set.of(((GarageUserPrincipal) i.getArgument(0)).getGarageId()));
        lenient().when(garageScope.resolveGarageId(any(), any())).thenAnswer(i -> {
            Long requested = i.getArgument(1);
            return requested != null ? requested : ((GarageUserPrincipal) i.getArgument(0)).getGarageId();
        });

        lenient().when(itemRepository.findByIdAndGarageIdForUpdate(anyLong(), anyLong()))
                .thenAnswer(i -> itemIn(i.getArgument(0), i.getArgument(1)));
        lenient().when(itemRepository.findByIdAndGarageId(anyLong(), anyLong()))
                .thenAnswer(i -> itemIn(i.getArgument(0), i.getArgument(1)));
        lenient().when(itemRepository.saveAndFlush(any(InventoryItem.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(itemRepository.findByGarageIdAndIdIn(anyLong(), any())).thenAnswer(i -> {
            Long garage = i.getArgument(0);
            Collection<Long> wanted = i.getArgument(1);
            return items.values().stream()
                    .filter(it -> it.getGarageId().equals(garage) && wanted.contains(it.getId())).toList();
        });

        lenient().when(movementRepository.save(any(StockMovement.class))).thenAnswer(i -> {
            StockMovement m = i.getArgument(0);
            m.setId(ids.incrementAndGet());
            movements.add(m);
            return m;
        });

        lenient().when(idempotencyRepository.findByGarageIdAndIdempotencyKey(anyLong(), anyString()))
                .thenAnswer(i -> keys.stream()
                        .filter(k -> k.getGarageId().equals(i.getArgument(0))
                                && k.getIdempotencyKey().equals(i.getArgument(1)))
                        .findFirst());
        lenient().when(idempotencyRepository.save(any(InventoryIdempotencyKey.class))).thenAnswer(i -> {
            keys.add(i.getArgument(0));
            return i.getArgument(0);
        });

        lenient().when(usageRepository.save(any(InventoryJobUsage.class))).thenAnswer(i -> {
            InventoryJobUsage u = i.getArgument(0);
            if (u.getId() == null) {
                u.setId(ids.incrementAndGet());
            }
            usages.put(u.getId(), u);
            return u;
        });
        lenient().when(usageRepository.saveAll(any())).thenAnswer(i -> i.getArgument(0));
        lenient().when(usageRepository.findByIdForUpdate(anyLong()))
                .thenAnswer(i -> Optional.ofNullable(usages.get((Long) i.getArgument(0))));
        lenient().when(usageRepository.findByGarageIdAndIdempotencyKey(anyLong(), anyString()))
                .thenAnswer(i -> usages.values().stream()
                        .filter(u -> u.getGarageId().equals(i.getArgument(0))
                                && i.getArgument(1).equals(u.getIdempotencyKey()))
                        .findFirst());
        lenient().when(usageRepository.lockByJobCardAndStatus(anyLong(), any()))
                .thenAnswer(i -> byJobAndStatus(i.getArgument(0), i.getArgument(1)));
        lenient().when(usageRepository.findByJobCardIdAndStatusOrderByUsedAtAscIdAsc(anyLong(), any()))
                .thenAnswer(i -> byJobAndStatus(i.getArgument(0), i.getArgument(1)));
        lenient().when(usageRepository.lockByInvoiceAndStatus(anyLong(), any())).thenAnswer(i -> usages.values()
                .stream()
                .filter(u -> i.getArgument(0).equals(u.getInvoiceId()) && u.getStatus() == i.getArgument(1))
                .sorted(Comparator.comparing(InventoryJobUsage::getId))
                .toList());
        lenient().when(usageRepository.findByJobCardIdOrderByUsedAtDescIdDesc(anyLong())).thenAnswer(i -> usages
                .values().stream()
                .filter(u -> u.getJobCardId().equals(i.getArgument(0)))
                .sorted(Comparator.comparing(InventoryJobUsage::getId).reversed())
                .toList());

        lenient().when(jobCardLocks.lockById(anyLong()))
                .thenAnswer(i -> Optional.ofNullable(jobCards.get((Long) i.getArgument(0))));
        lenient().when(jobCardLocks.findIdByJobCardNumber(anyString())).thenAnswer(i -> jobCards.values().stream()
                .filter(j -> j.getJobCardNumber().equals(i.getArgument(0))).map(JobCard::getId).findFirst());
        lenient().when(jobCardLocks.countInvoicesNotInStatus(anyLong(), eq(InvoiceStatus.CANCELLED)))
                .thenAnswer(i -> invoiceCountByJob.getOrDefault((Long) i.getArgument(0), 0L));
        lenient().when(jobCardRepository.findById(anyLong()))
                .thenAnswer(i -> Optional.ofNullable(jobCards.get((Long) i.getArgument(0))));
        lenient().when(jobCardRepository.findAllById(any())).thenAnswer(i -> {
            List<JobCard> out = new ArrayList<>();
            for (Object id : (Iterable<?>) i.getArgument(0)) {
                JobCard j = jobCards.get((Long) id);
                if (j != null) {
                    out.add(j);
                }
            }
            return out;
        });
        lenient().when(userRepository.findById(anyLong())).thenReturn(Optional.empty());
        lenient().when(userRepository.findAllById(any())).thenReturn(List.of());
    }

    private Optional<InventoryItem> itemIn(Long id, Long garage) {
        InventoryItem item = items.get(id);
        return item != null && item.getGarageId().equals(garage) ? Optional.of(item) : Optional.empty();
    }

    private List<InventoryJobUsage> byJobAndStatus(Long jobCardId, JobUsageStatus status) {
        return usages.values().stream()
                .filter(u -> u.getJobCardId().equals(jobCardId) && u.getStatus() == status)
                .sorted(Comparator.comparing(InventoryJobUsage::getId))
                .toList();
    }

    InventoryItem item(long id, long garage, String qty, Long avgCost) {
        InventoryItem item = new InventoryItem();
        item.setId(id);
        item.setGarageId(garage);
        item.setName("Part " + id);
        item.setPartNumber("PN-" + id);
        item.setUnit("pcs");
        item.setQuantity(new BigDecimal(qty).setScale(3));
        item.setInProgressQuantity(BigDecimal.ZERO.setScale(3));
        item.setReorderLevel(BigDecimal.ZERO);
        item.setActive(true);
        item.setAverageUnitCostMinor(avgCost);
        items.put(id, item);
        return item;
    }

    JobCard jobCard(long id, long garageId, String number) {
        Garage garage = new Garage();
        garage.setId(garageId);
        JobCard jc = new JobCard();
        jc.setId(id);
        jc.setGarage(garage);
        jc.setJobCardNumber(number);
        jc.setStatus(JobCardStatus.REPAIR_IN_PROGRESS);
        jobCards.put(id, jc);
        return jc;
    }

    static GarageUserPrincipal principal(Long userId, Long garageId, String... roles) {
        return new GarageUserPrincipal(userId, garageId, "u" + userId, "x", "Test", "User", null, "9000000000",
                false, UserStatus.ACTIVE, new HashSet<>(Arrays.asList(roles)), Set.of(), List.of());
    }

    static BigDecimal q(String value) {
        return new BigDecimal(value).setScale(3);
    }
}
