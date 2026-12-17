package com.garageos.modules.inventory.service.impl;

import com.garageos.core.enums.inventory.JobUsageStatus;
import com.garageos.core.exception.BusinessException;
import com.garageos.modules.inventory.dto.response.ConsumptionReportResponse;
import com.garageos.modules.inventory.dto.response.ValuationReportResponse;
import com.garageos.modules.inventory.entity.InventoryItem;
import com.garageos.modules.inventory.entity.InventoryJobUsage;
import com.garageos.modules.inventory.repository.InventoryItemRepository;
import com.garageos.modules.inventory.repository.InventoryJobUsageRepository;
import com.garageos.modules.inventory.service.InventoryReportService;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/** Inventory reports (OWNER / MANAGER / INVENTORY_MANAGER). Values in paise; uncosted lines are counted, not valued. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InventoryReportServiceImpl implements InventoryReportService {

    static final int MAX_RANGE_DAYS = 366;

    private final InventoryJobUsageRepository usageRepository;
    private final InventoryItemRepository itemRepository;
    private final JobCardRepository jobCardRepository;
    private final InventoryScopeResolver scopeResolver;

    @Override
    public ConsumptionReportResponse consumption(LocalDate from, LocalDate to, Long garageId, boolean allGarages) {

        List<Long> garageIds = scopeResolver.resolve(garageId, allGarages);

        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;

        if (start.isAfter(end)) {
            throw new BusinessException("'from' must be on or before 'to'.");
        }
        if (ChronoUnit.DAYS.between(start, end) >= MAX_RANGE_DAYS) {
            throw new BusinessException("Choose a period of at most one year.");
        }

        var startAt = start.atStartOfDay();
        var endAt = end.plusDays(1).atStartOfDay().minusNanos(1);

        List<InventoryJobUsage> consumed = usageRepository.findByGarageIdInAndStatusAndConsumedAtBetween(
                garageIds, JobUsageStatus.CONSUMED, startAt, endAt);

        List<InventoryJobUsage> wasted = usageRepository.findByGarageIdInAndWastedAtBetween(garageIds, startAt, endAt);

        Map<Long, InventoryItem> items = loadItems(garageIds, consumed, wasted);

        Map<Long, ItemAcc> byItem = new LinkedHashMap<>();
        Map<Long, JobAcc> byJob = new LinkedHashMap<>();
        long total = 0;
        long wastedTotal = 0;
        long withoutCost = 0;

        for (InventoryJobUsage u : consumed) {

            BigDecimal qty = u.remaining();
            Long value = InventoryStockLedger.value(qty, u.getUnitCostSnapshotMinor());

            if (value == null) {
                withoutCost++;
            }

            long v = value == null ? 0 : value;
            total += v;

            ItemAcc ia = byItem.computeIfAbsent(u.getItemId(), k -> new ItemAcc());
            ia.qty = ia.qty.add(qty);
            ia.value += v;

            JobAcc ja = byJob.computeIfAbsent(u.getJobCardId(), k -> new JobAcc());
            ja.qty = ja.qty.add(qty);
            ja.value += v;
            ja.lines++;
        }

        for (InventoryJobUsage u : wasted) {

            Long value = InventoryStockLedger.value(u.getWastedQty(), u.getUnitCostSnapshotMinor());
            long v = value == null ? 0 : value;
            wastedTotal += v;

            ItemAcc ia = byItem.computeIfAbsent(u.getItemId(), k -> new ItemAcc());
            ia.wastedQty = ia.wastedQty.add(u.getWastedQty());
            ia.wastedValue += v;
        }

        Map<Long, String> jobNumbers = byJob.isEmpty() ? Map.of()
                : jobCardRepository.findAllById(byJob.keySet()).stream()
                .collect(Collectors.toMap(JobCard::getId,
                        j -> j.getJobCardNumber() == null ? "" : j.getJobCardNumber()));

        List<ConsumptionReportResponse.ByItem> itemRows = byItem.entrySet().stream()
                .map(e -> {
                    InventoryItem item = items.get(e.getKey());
                    ItemAcc a = e.getValue();
                    return ConsumptionReportResponse.ByItem.builder()
                            .itemId(e.getKey())
                            .itemName(item == null ? null : item.getName())
                            .partNumber(item == null ? null : item.getPartNumber())
                            .unit(item == null ? null : item.getUnit())
                            .quantity(InventoryStockLedger.scale(a.qty))
                            .valueMinor(a.value)
                            .wastedQuantity(InventoryStockLedger.scale(a.wastedQty))
                            .wastedValueMinor(a.wastedValue)
                            .build();
                })
                .sorted(Comparator.comparingLong(ConsumptionReportResponse.ByItem::getValueMinor).reversed()
                        .thenComparing(r -> r.getQuantity(), Comparator.reverseOrder()))
                .toList();

        List<ConsumptionReportResponse.ByJob> jobRows = byJob.entrySet().stream()
                .map(e -> ConsumptionReportResponse.ByJob.builder()
                        .jobCardId(e.getKey())
                        .jobCardNumber(jobNumbers.get(e.getKey()))
                        .quantity(InventoryStockLedger.scale(e.getValue().qty))
                        .lineCount(e.getValue().lines)
                        .valueMinor(e.getValue().value)
                        .build())
                .sorted(Comparator.comparingLong(ConsumptionReportResponse.ByJob::getValueMinor).reversed())
                .toList();

        return ConsumptionReportResponse.builder()
                .from(start)
                .to(end)
                .garageIds(garageIds)
                .totalValueMinor(total)
                .wastedValueMinor(wastedTotal)
                .linesWithoutCost(withoutCost)
                .byItem(itemRows)
                .byJob(jobRows)
                .build();
    }

    @Override
    public ValuationReportResponse valuation(Long garageId, boolean allGarages) {

        List<Long> garageIds = scopeResolver.resolve(garageId, allGarages);

        List<InventoryItem> items = itemRepository.findByGarageIdInAndActiveTrueOrderByNameAscIdAsc(garageIds);

        Map<Long, Long> inProgressValue = new HashMap<>();
        for (InventoryJobUsage u : usageRepository.findByGarageIdInAndStatus(garageIds, JobUsageStatus.IN_PROGRESS)) {
            Long v = InventoryStockLedger.value(u.remaining(), u.getUnitCostSnapshotMinor());
            if (v != null) {
                inProgressValue.merge(u.getItemId(), v, Long::sum);
            }
        }

        long stockTotal = 0;
        long inProgressTotal = 0;
        long withoutCost = 0;
        List<ValuationReportResponse.Row> rows = new ArrayList<>();

        for (InventoryItem i : items) {

            Long avg = i.getAverageUnitCostMinor();
            Long stockValue = InventoryStockLedger.value(i.getQuantity(), avg);
            Long ipValue = inProgressValue.get(i.getId());

            if (avg == null) {
                withoutCost++;
            }
            if (stockValue != null) {
                stockTotal += stockValue;
            }
            if (ipValue != null) {
                inProgressTotal += ipValue;
            }

            rows.add(ValuationReportResponse.Row.builder()
                    .itemId(i.getId())
                    .garageId(i.getGarageId())
                    .itemName(i.getName())
                    .partNumber(i.getPartNumber())
                    .unit(i.getUnit())
                    .availableQuantity(i.getQuantity())
                    .inProgressQuantity(i.getInProgressQuantity())
                    .averageUnitCostMinor(avg)
                    .stockValueMinor(stockValue)
                    .inProgressValueMinor(ipValue)
                    .build());
        }

        return ValuationReportResponse.builder()
                .garageIds(garageIds)
                .totalStockValueMinor(stockTotal)
                .totalInProgressValueMinor(inProgressTotal)
                .itemsWithoutCost(withoutCost)
                .items(rows)
                .build();
    }

    private Map<Long, InventoryItem> loadItems(
            List<Long> garageIds, List<InventoryJobUsage> a, List<InventoryJobUsage> b) {

        Map<Long, Set<Long>> byGarage = new HashMap<>();

        for (InventoryJobUsage u : a) {
            byGarage.computeIfAbsent(u.getGarageId(), k -> new HashSet<>()).add(u.getItemId());
        }
        for (InventoryJobUsage u : b) {
            byGarage.computeIfAbsent(u.getGarageId(), k -> new HashSet<>()).add(u.getItemId());
        }

        Map<Long, InventoryItem> items = new HashMap<>();
        byGarage.forEach((garageId, ids) -> {
            if (garageIds.contains(garageId)) {
                itemRepository.findByGarageIdAndIdIn(garageId, ids).forEach(i -> items.put(i.getId(), i));
            }
        });

        return items;
    }

    private static final class ItemAcc {
        BigDecimal qty = BigDecimal.ZERO;
        long value;
        BigDecimal wastedQty = BigDecimal.ZERO;
        long wastedValue;
    }

    private static final class JobAcc {
        BigDecimal qty = BigDecimal.ZERO;
        long value;
        int lines;
    }
}
