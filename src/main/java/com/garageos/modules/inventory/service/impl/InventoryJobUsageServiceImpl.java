package com.garageos.modules.inventory.service.impl;

import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.audit.AuditEventType;
import com.garageos.core.enums.inventory.JobUsageStatus;
import com.garageos.core.enums.inventory.ReturnCondition;
import com.garageos.core.enums.inventory.StockMovementType;
import com.garageos.core.enums.inventory.StockReferenceType;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.inventory.dto.request.JobUsageRequest;
import com.garageos.modules.inventory.dto.request.JobUsageReturnRequest;
import com.garageos.modules.inventory.dto.response.JobUsageResponse;
import com.garageos.modules.inventory.dto.response.OutstandingUsageResponse;
import com.garageos.modules.inventory.entity.InventoryItem;
import com.garageos.modules.inventory.entity.InventoryJobUsage;
import com.garageos.modules.inventory.repository.InventoryItemRepository;
import com.garageos.modules.inventory.repository.InventoryJobCardRepository;
import com.garageos.modules.inventory.repository.InventoryJobUsageRepository;
import com.garageos.modules.inventory.service.InventoryJobUsageService;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Lock order (deadlock-free): job card row -> usage rows -> item rows (items in ascending id). Recording usage and
 * invoice consumption both take the job card lock first, so a part can never slip onto a job while its invoice is
 * being generated; the item row lock keeps the no-negative rule race-free (two requests for the last unit: one wins).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InventoryJobUsageServiceImpl implements InventoryJobUsageService {

    /** Job card states in which no more parts may be taken for the job. */
    static final Set<JobCardStatus> CLOSED_STATES = EnumSet.of(
            JobCardStatus.CANCELLED, JobCardStatus.CLOSED, JobCardStatus.DELIVERED);

    private static final int MAX_LIST = 200;

    private final InventoryJobUsageRepository usageRepository;
    private final InventoryItemRepository itemRepository;
    private final InventoryJobCardRepository jobCardLocks;
    private final JobCardRepository jobCardRepository;
    private final UserRepository userRepository;
    private final InventoryStockLedger ledger;
    private final GarageScope garageScope;
    private final InventoryScopeResolver scopeResolver;

    /** Optional so hand-built test instances keep working; always present in the app. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.garageos.modules.audit.service.AuditService auditService;

    // ------------------------------------------------------------------
    // Record usage: Available -> In progress
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public JobUsageResponse record(JobUsageRequest request, String idempotencyKeyHeader) {

        GarageUserPrincipal principal = garageScope.principal();
        String key = InventoryStockLedger.key(idempotencyKeyHeader, request.getIdempotencyKey());

        Long jobCardId = resolveJobCardId(request.getJobCardId(), request.getJobCardNumber());

        JobCard jobCard = jobCardLocks.lockById(jobCardId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found."));

        Long garageId = requireStaffGarage(principal, jobCard);

        if (key != null) {
            Optional<InventoryJobUsage> existing = usageRepository.findByGarageIdAndIdempotencyKey(garageId, key);

            if (existing.isPresent()) {
                InventoryJobUsage usage = existing.get();
                if (!usage.getItemId().equals(request.getItemId()) || !usage.getJobCardId().equals(jobCardId)) {
                    throw new BusinessException("This idempotency key was already used for a different request.");
                }
                // Retry of a request that already succeeded: never move stock twice.
                return toResponse(usage, true);
            }
        }

        if (jobCard.getStatus() != null && CLOSED_STATES.contains(jobCard.getStatus())) {
            throw new BusinessException("This job card is " + jobCard.getStatus().name().toLowerCase(Locale.ROOT)
                    .replace('_', ' ') + ". Parts can no longer be added.");
        }

        if (jobCardLocks.countInvoicesNotInStatus(jobCardId, InvoiceStatus.CANCELLED) > 0) {
            throw new BusinessException("This job card has already been invoiced. Parts can no longer be added.");
        }

        InventoryItem item = itemRepository.findByIdAndGarageIdForUpdate(request.getItemId(), garageId)
                .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

        if (!item.isActive()) {
            throw new BusinessException("This part is inactive. Reactivate it before using it on a job.");
        }

        BigDecimal quantity = InventoryStockLedger.scale(request.getQuantity());

        if (quantity.signum() <= 0) {
            throw new BusinessException("Quantity must be greater than zero.");
        }

        if (item.getQuantity().compareTo(quantity) < 0) {
            throw new BusinessException(
                    "Insufficient stock. Available: " + item.getQuantity().stripTrailingZeros().toPlainString()
                            + " " + item.getUnit() + ".");
        }

        InventoryJobUsage usage = new InventoryJobUsage();
        usage.setGarageId(garageId);
        usage.setItemId(item.getId());
        usage.setJobCardId(jobCardId);
        usage.setQuantity(quantity);
        usage.setReturnedQty(zero());
        usage.setWastedQty(zero());
        usage.setStatus(JobUsageStatus.IN_PROGRESS);
        usage.setUnitCostSnapshotMinor(item.getAverageUnitCostMinor());
        usage.setUsedByUserId(principal.getId());
        usage.setUsedAt(LocalDateTime.now());
        usage.setIdempotencyKey(key);
        usage.setNotes(blankToNull(request.getNotes()));

        usage = usageRepository.save(usage);

        item.setInProgressQuantity(InventoryStockLedger.scale(inProgress(item).add(quantity)));

        ledger.apply(item, StockMovementType.STOCK_OUT, quantity, "Used on job " + jobCard.getJobCardNumber(),
                jobCardId, principal.getId(), StockReferenceType.JOB_USE, usage.getId(),
                usage.getUnitCostSnapshotMinor());

        return toResponse(usage, item, jobCard.getJobCardNumber());
    }

    // ------------------------------------------------------------------
    // Return before invoicing
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public JobUsageResponse returnUsage(Long usageId, JobUsageReturnRequest request, String idempotencyKeyHeader) {

        GarageUserPrincipal principal = garageScope.principal();
        String key = InventoryStockLedger.key(idempotencyKeyHeader, request.getIdempotencyKey());

        InventoryJobUsage usage = usageRepository.findByIdForUpdate(usageId)
                .filter(u -> GarageScope.isMemberOfGarage(garageScope, principal, u.getGarageId()))
                .orElseThrow(() -> new ResourceNotFoundException("Usage not found."));

        String operation = "USAGE_RETURN_" + usage.getId();

        if (ledger.replay(usage.getGarageId(), key, operation).isPresent()) {
            return toResponse(usage, true);
        }

        if (usage.getStatus() == JobUsageStatus.CONSUMED) {
            throw new BusinessException("This part has already been invoiced and cannot be returned.");
        }

        if (usage.getStatus() != JobUsageStatus.IN_PROGRESS) {
            throw new BusinessException("Nothing left to return on this entry.");
        }

        BigDecimal quantity = InventoryStockLedger.scale(request.getQuantity());
        BigDecimal remaining = usage.remaining();

        if (quantity.signum() <= 0) {
            throw new BusinessException("Quantity must be greater than zero.");
        }

        InventoryItem item = itemRepository.findByIdAndGarageIdForUpdate(usage.getItemId(), usage.getGarageId())
                .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

        if (quantity.compareTo(remaining) > 0) {
            throw new BusinessException("You can return at most "
                    + remaining.stripTrailingZeros().toPlainString() + " " + item.getUnit() + ".");
        }

        item.setInProgressQuantity(InventoryStockLedger.scale(nonNegative(inProgress(item).subtract(quantity), item)));

        String jobCardNumber = jobCardNumber(usage.getJobCardId());

        if (request.getCondition() == ReturnCondition.UNUSED) {

            usage.setReturnedQty(InventoryStockLedger.scale(usage.getReturnedQty().add(quantity)));

            // Back on the shelf at the cost it left with, so the average stays honest.
            if (usage.getUnitCostSnapshotMinor() != null) {
                ledger.applyReceivedCost(item, quantity, usage.getUnitCostSnapshotMinor());
            }

            ledger.apply(item, StockMovementType.STOCK_IN, quantity, "Returned unused from job " + jobCardNumber,
                    usage.getJobCardId(), principal.getId(), StockReferenceType.JOB_RETURN, usage.getId(),
                    usage.getUnitCostSnapshotMinor());

        } else {

            // DAMAGED: wastage. In progress goes down; the shelf (Available) never comes back up.
            usage.setWastedQty(InventoryStockLedger.scale(usage.getWastedQty().add(quantity)));
            usage.setWastedAt(LocalDateTime.now());
            itemRepository.saveAndFlush(item);

            audit(usage, quantity);
        }

        if (request.getNotes() != null && !request.getNotes().isBlank()) {
            String note = usage.getNotes() == null ? request.getNotes().trim()
                    : usage.getNotes() + " | " + request.getNotes().trim();
            usage.setNotes(note.length() > 255 ? note.substring(0, 255) : note);
        }

        if (usage.remaining().signum() == 0) {
            usage.setStatus(usage.getWastedQty().signum() > 0 ? JobUsageStatus.WASTED : JobUsageStatus.RETURNED);
        }

        usage = usageRepository.save(usage);

        ledger.remember(usage.getGarageId(), key, operation, usage.getId());

        return toResponse(usage, item, jobCardNumber);
    }

    // ------------------------------------------------------------------
    // Reads
    // ------------------------------------------------------------------

    @Override
    public List<JobUsageResponse> list(Long jobCardId, String jobCardNumber, Long itemId) {

        GarageUserPrincipal principal = garageScope.principal();

        List<InventoryJobUsage> rows;

        if (jobCardId != null || (jobCardNumber != null && !jobCardNumber.isBlank())) {

            JobCard jobCard = readJobCard(principal, jobCardId, jobCardNumber);

            rows = usageRepository.findByJobCardIdOrderByUsedAtDescIdDesc(jobCard.getId()).stream()
                    .filter(u -> itemId == null || itemId.equals(u.getItemId()))
                    .limit(MAX_LIST)
                    .toList();

        } else if (itemId != null) {

            Long garageId = garageScope.resolveGarageId(principal, null);

            itemRepository.findByIdAndGarageId(itemId, garageId)
                    .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

            rows = usageRepository.findTop200ByGarageIdAndItemIdOrderByUsedAtDescIdDesc(garageId, itemId);

        } else {
            throw new BusinessException("Give a job card or a part.");
        }

        return toResponses(rows);
    }

    @Override
    public List<JobUsageResponse> inProgress(Long garageId, boolean allGarages) {

        List<Long> garageIds = scopeResolver.resolve(garageId, allGarages);

        List<InventoryJobUsage> rows = usageRepository
                .findByGarageIdInAndStatus(garageIds, JobUsageStatus.IN_PROGRESS).stream()
                .sorted(Comparator.comparing(InventoryJobUsage::getUsedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(InventoryJobUsage::getId))
                .limit(500)
                .toList();

        return toResponses(rows);
    }

    @Override
    public OutstandingUsageResponse outstanding(Long jobCardId, String jobCardNumber) {

        JobCard jobCard = readJobCard(garageScope.principal(), jobCardId, jobCardNumber);

        List<InventoryJobUsage> rows = usageRepository
                .findByJobCardIdAndStatusOrderByUsedAtAscIdAsc(jobCard.getId(), JobUsageStatus.IN_PROGRESS);

        BigDecimal total = rows.stream().map(InventoryJobUsage::remaining).reduce(zero(), BigDecimal::add);

        return OutstandingUsageResponse.builder()
                .jobCardId(jobCard.getId())
                .jobCardNumber(jobCard.getJobCardNumber())
                .count(rows.size())
                .totalQuantity(InventoryStockLedger.scale(total))
                .usages(toResponses(rows))
                .build();
    }

    // ------------------------------------------------------------------
    // Invoice hooks (called inside the invoice transaction)
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public int consumeForInvoice(Long jobCardId, Long invoiceId) {

        if (jobCardId == null || invoiceId == null) {
            return 0;
        }

        // Same first lock as record(): no part can be added to this job while we consume.
        jobCardLocks.lockById(jobCardId);

        List<InventoryJobUsage> rows = usageRepository.lockByJobCardAndStatus(jobCardId, JobUsageStatus.IN_PROGRESS);

        if (rows.isEmpty()) {
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        Map<Long, BigDecimal> perItem = new TreeMap<>();
        Map<Long, Long> itemGarage = new HashMap<>();
        int consumed = 0;

        for (InventoryJobUsage u : rows) {

            BigDecimal remaining = u.remaining();

            if (remaining.signum() <= 0) {
                // Defensive: fully returned / wasted rows should never still be IN_PROGRESS.
                u.setStatus(u.getWastedQty().signum() > 0 ? JobUsageStatus.WASTED : JobUsageStatus.RETURNED);
                continue;
            }

            u.setStatus(JobUsageStatus.CONSUMED);
            u.setInvoiceId(invoiceId);
            u.setConsumedAt(now);
            perItem.merge(u.getItemId(), remaining, BigDecimal::add);
            itemGarage.put(u.getItemId(), u.getGarageId());
            consumed++;
        }

        usageRepository.saveAll(rows);

        for (Map.Entry<Long, BigDecimal> e : perItem.entrySet()) {

            InventoryItem item = itemRepository.findByIdAndGarageIdForUpdate(e.getKey(), itemGarage.get(e.getKey()))
                    .orElse(null);

            if (item == null) {
                continue;
            }

            item.setInProgressQuantity(InventoryStockLedger.scale(
                    nonNegative(inProgress(item).subtract(e.getValue()), item)));
            itemRepository.saveAndFlush(item);
        }

        log.info("[INVENTORY] Invoice consumed job usage. jobCardId={}, invoiceId={}, rows={}",
                jobCardId, invoiceId, consumed);

        return consumed;
    }

    @Override
    @Transactional
    public int revertForInvoice(Long jobCardId, Long invoiceId) {

        if (invoiceId == null) {
            return 0;
        }

        if (jobCardId != null) {
            jobCardLocks.lockById(jobCardId);
        }

        List<InventoryJobUsage> rows = usageRepository.lockByInvoiceAndStatus(invoiceId, JobUsageStatus.CONSUMED);

        if (rows.isEmpty()) {
            return 0;
        }

        Map<Long, BigDecimal> perItem = new TreeMap<>();
        Map<Long, Long> itemGarage = new HashMap<>();

        for (InventoryJobUsage u : rows) {
            u.setStatus(JobUsageStatus.IN_PROGRESS);
            u.setInvoiceId(null);
            u.setConsumedAt(null);
            perItem.merge(u.getItemId(), u.remaining(), BigDecimal::add);
            itemGarage.put(u.getItemId(), u.getGarageId());
        }

        usageRepository.saveAll(rows);

        for (Map.Entry<Long, BigDecimal> e : perItem.entrySet()) {

            InventoryItem item = itemRepository.findByIdAndGarageIdForUpdate(e.getKey(), itemGarage.get(e.getKey()))
                    .orElse(null);

            if (item == null) {
                continue;
            }

            item.setInProgressQuantity(InventoryStockLedger.scale(inProgress(item).add(e.getValue())));
            itemRepository.saveAndFlush(item);
        }

        log.info("[INVENTORY] Invoice cancelled; job usage back in progress. invoiceId={}, rows={}",
                invoiceId, rows.size());

        return rows.size();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Long resolveJobCardId(Long jobCardId, String jobCardNumber) {

        if (jobCardId != null) {
            return jobCardId;
        }

        if (jobCardNumber == null || jobCardNumber.isBlank()) {
            throw new BusinessException("Choose a job card.");
        }

        return jobCardLocks.findIdByJobCardNumber(jobCardNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found."));
    }

    private JobCard readJobCard(GarageUserPrincipal principal, Long jobCardId, String jobCardNumber) {

        Long id = resolveJobCardId(jobCardId, jobCardNumber);

        JobCard jobCard = jobCardRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found."));

        requireStaffGarage(principal, jobCard);

        return jobCard;
    }

    /** The job card's garage, when the caller is staff of it; otherwise not found (never confirms other tenants). */
    private Long requireStaffGarage(GarageUserPrincipal principal, JobCard jobCard) {

        if (jobCard.getGarage() == null
                || !GarageScope.isMemberOfGarage(garageScope, principal, jobCard.getGarage().getId())) {
            throw new ResourceNotFoundException("Job card not found.");
        }

        return jobCard.getGarage().getId();
    }

    private static BigDecimal inProgress(InventoryItem item) {
        return item.getInProgressQuantity() == null ? BigDecimal.ZERO : item.getInProgressQuantity();
    }

    private static BigDecimal nonNegative(BigDecimal value, InventoryItem item) {

        if (value.signum() < 0) {
            log.warn("[INVENTORY] In-progress quantity would go negative; clamped to 0. itemId={}", item.getId());
            return BigDecimal.ZERO;
        }

        return value;
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(InventoryStockLedger.QTY_SCALE);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String jobCardNumber(Long jobCardId) {
        return jobCardRepository.findById(jobCardId).map(JobCard::getJobCardNumber).orElse(null);
    }

    private void audit(InventoryJobUsage usage, BigDecimal quantity) {

        if (auditService == null) {
            return;
        }

        try {
            auditService.record(AuditEventType.INVENTORY_PARTS_WASTED, "INVENTORY_JOB_USAGE", usage.getId(),
                    usage.getGarageId(), Map.of(
                            "itemId", usage.getItemId(),
                            "jobCardId", usage.getJobCardId(),
                            "quantity", quantity.stripTrailingZeros().toPlainString()));
        } catch (RuntimeException e) {
            // Best-effort; the usage row records the wastage.
        }
    }

    private JobUsageResponse toResponse(InventoryJobUsage usage, boolean loadItem) {

        InventoryItem item = loadItem
                ? itemRepository.findByIdAndGarageId(usage.getItemId(), usage.getGarageId()).orElse(null)
                : null;

        return toResponse(usage, item, jobCardNumber(usage.getJobCardId()));
    }

    private JobUsageResponse toResponse(InventoryJobUsage u, InventoryItem item, String jobCardNumber) {
        return build(u, item, jobCardNumber,
                u.getUsedByUserId() == null ? null
                        : userRepository.findById(u.getUsedByUserId())
                        .map(InventoryReceiptServiceImpl::displayName).orElse(null),
                true);
    }

    private List<JobUsageResponse> toResponses(List<InventoryJobUsage> rows) {

        if (rows.isEmpty()) {
            return List.of();
        }

        Map<Long, Set<Long>> itemIdsByGarage = rows.stream().collect(Collectors.groupingBy(
                InventoryJobUsage::getGarageId,
                Collectors.mapping(InventoryJobUsage::getItemId, Collectors.toSet())));

        Map<Long, InventoryItem> items = new HashMap<>();
        itemIdsByGarage.forEach((garageId, ids) ->
                itemRepository.findByGarageIdAndIdIn(garageId, ids).forEach(i -> items.put(i.getId(), i)));

        Set<Long> jobIds = rows.stream().map(InventoryJobUsage::getJobCardId).collect(Collectors.toSet());
        Map<Long, String> numbers = jobCardRepository.findAllById(jobIds).stream()
                .collect(Collectors.toMap(JobCard::getId, j -> j.getJobCardNumber() == null ? "" : j.getJobCardNumber()));

        Set<Long> userIds = rows.stream().map(InventoryJobUsage::getUsedByUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> users = userIds.isEmpty() ? Map.of()
                : userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, InventoryReceiptServiceImpl::displayName));

        return rows.stream()
                .map(u -> build(u, items.get(u.getItemId()), numbers.get(u.getJobCardId()),
                        u.getUsedByUserId() == null ? null : users.get(u.getUsedByUserId()), false))
                .toList();
    }

    private static JobUsageResponse build(
            InventoryJobUsage u, InventoryItem item, String jobCardNumber, String usedBy, boolean withBalances) {

        BigDecimal remaining = u.remaining();

        return JobUsageResponse.builder()
                .id(u.getId())
                .garageId(u.getGarageId())
                .itemId(u.getItemId())
                .itemName(item == null ? null : item.getName())
                .partNumber(item == null ? null : item.getPartNumber())
                .unit(item == null ? null : item.getUnit())
                .thumbnailPath(item == null ? null : InventoryItemViews.thumbnailPath(item))
                .jobCardId(u.getJobCardId())
                .jobCardNumber(jobCardNumber)
                .quantity(u.getQuantity())
                .returnedQuantity(u.getReturnedQty())
                .wastedQuantity(u.getWastedQty())
                .remainingQuantity(remaining)
                .consumedQuantity(u.getStatus() == JobUsageStatus.CONSUMED ? remaining : zero())
                .status(u.getStatus().name())
                .unitCostSnapshotMinor(u.getUnitCostSnapshotMinor())
                .usedByUserId(u.getUsedByUserId())
                .usedByName(usedBy)
                .usedAt(u.getUsedAt())
                .consumedAt(u.getConsumedAt())
                .invoiceId(u.getInvoiceId())
                .notes(u.getNotes())
                .itemAvailableQuantity(withBalances && item != null ? item.getQuantity() : null)
                .itemInProgressQuantity(withBalances && item != null ? inProgress(item) : null)
                .build();
    }
}
