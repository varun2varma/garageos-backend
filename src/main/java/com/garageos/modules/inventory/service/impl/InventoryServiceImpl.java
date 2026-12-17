package com.garageos.modules.inventory.service.impl;

import com.garageos.core.enums.audit.AuditEventType;
import com.garageos.core.enums.inventory.JobUsageStatus;
import com.garageos.core.enums.inventory.StockMovementType;
import com.garageos.core.enums.inventory.StockReferenceType;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.inventory.dto.request.CreateInventoryItemRequest;
import com.garageos.modules.inventory.dto.request.StockMovementRequest;
import com.garageos.modules.inventory.dto.request.UpdateInventoryItemRequest;
import com.garageos.modules.inventory.dto.response.InventoryItemResponse;
import com.garageos.modules.inventory.dto.response.InventorySummaryResponse;
import com.garageos.modules.inventory.dto.response.StockMovementResponse;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.garage.repository.GarageRepository;
import com.garageos.modules.inventory.entity.InventoryItem;
import com.garageos.modules.inventory.entity.InventorySupplier;
import com.garageos.modules.inventory.entity.InventoryJobUsage;
import com.garageos.modules.inventory.pdf.InventoryLabelRenderer;
import com.garageos.modules.inventory.repository.InventoryJobUsageRepository;
import com.garageos.modules.inventory.repository.InventorySupplierRepository;
import com.garageos.modules.inventory.entity.StockMovement;
import com.garageos.modules.inventory.repository.InventoryItemRepository;
import com.garageos.modules.inventory.repository.StockMovementRepository;
import com.garageos.modules.inventory.service.InventoryService;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Inventory MVP. Every operation is scoped to one garage resolved through
 * {@link GarageScope} (the caller's own garage, or - for reads by an OWNER -
 * a garage they hold an active membership in). Roles are enforced at the
 * controller; garage isolation is enforced here.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InventoryServiceImpl implements InventoryService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int QTY_SCALE = 3;

    private final InventoryItemRepository itemRepository;
    private final StockMovementRepository movementRepository;
    private final JobCardRepository jobCardRepository;
    private final UserRepository userRepository;
    private final GarageScope garageScope;
    private final InventorySupplierRepository supplierRepository;
    private final InventoryJobUsageRepository usageRepository;
    private final GarageRepository garageRepository;
    private final InventoryStockLedger ledger;
    private final InventoryPhotoStore photoStore;
    private final InventoryScopeResolver scopeResolver;

    /** Optional so hand-built test instances keep working; always present in the app. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.garageos.modules.audit.service.AuditService auditService;

    static final int MAX_LABEL_ITEMS = 200;
    static final int MAX_LABEL_COPIES = 50;
    static final int MAX_LABELS = 1000;

    /** No 0/O/1/I: unambiguous when read aloud or typed by hand. */
    private static final char[] BARCODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();
    static final String BARCODE_PREFIX = "GST";
    private static final int BARCODE_RANDOM_LENGTH = 7;
    private static final SecureRandom RANDOM = new SecureRandom();

    // ------------------------------------------------------------------
    // Catalogue
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public InventoryItemResponse createItem(CreateInventoryItemRequest request) {

        GarageUserPrincipal principal = garageScope.principal();
        Long garageId = garageScope.resolveGarageId(principal, null);

        String partNumber = normalizePartNumber(request.getPartNumber());

        if (partNumber != null && itemRepository.existsByGarageIdAndPartNumber(garageId, partNumber)) {
            throw new BusinessException("A part with this part number already exists.");
        }

        InventoryItem item = new InventoryItem();
        item.setGarageId(garageId);
        item.setName(request.getName().trim());
        item.setPartNumber(partNumber);
        item.setUnit(request.getUnit().trim());
        item.setReorderLevel(scale(request.getReorderLevel() == null
                ? BigDecimal.ZERO : request.getReorderLevel()));
        item.setQuantity(BigDecimal.ZERO.setScale(QTY_SCALE));
        item.setInProgressQuantity(BigDecimal.ZERO.setScale(QTY_SCALE));
        item.setActive(true);
        item.setSupplierId(validSupplierId(garageId, request.getSupplierId()));
        item.setRackLocation(blankToNull(request.getRackLocation()));
        item.setCategory(blankToNull(request.getCategory()));
        item.setSellingPriceMinor(request.getSellingPriceMinor());
        item.setAverageUnitCostMinor(request.getAverageUnitCostMinor());
        item.setBarcodeEnabled(true);

        if (!Boolean.FALSE.equals(request.getGenerateBarcode())) {
            item.setBarcodeValue(newBarcodeValue(garageId));
        }

        item = itemRepository.saveAndFlush(item);

        BigDecimal opening = request.getOpeningQuantity();

        if (opening != null && opening.signum() > 0) {
            ledger.apply(item, StockMovementType.STOCK_IN, scale(opening), "Opening stock", null,
                    principal.getId(), StockReferenceType.MANUAL, null, item.getAverageUnitCostMinor());
        }

        return toResponse(item);
    }

    @Override
    @Transactional
    public InventoryItemResponse updateItem(Long id, UpdateInventoryItemRequest request) {

        GarageUserPrincipal principal = garageScope.principal();
        Long garageId = garageScope.resolveGarageId(principal, null);

        InventoryItem item = itemRepository.findByIdAndGarageId(id, garageId)
                .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

        String partNumber = normalizePartNumber(request.getPartNumber());

        if (partNumber != null
                && !partNumber.equals(item.getPartNumber())
                && itemRepository.existsByGarageIdAndPartNumber(garageId, partNumber)) {
            throw new BusinessException("A part with this part number already exists.");
        }

        item.setName(request.getName().trim());
        item.setPartNumber(partNumber);
        item.setUnit(request.getUnit().trim());
        item.setReorderLevel(scale(request.getReorderLevel()));
        item.setActive(request.getActive());

        // V90 fields: null = unchanged (older clients do not send them).
        if (request.getSupplierId() != null) {
            item.setSupplierId(request.getSupplierId() == 0
                    ? null : validSupplierId(garageId, request.getSupplierId()));
        }
        if (request.getRackLocation() != null) {
            item.setRackLocation(blankToNull(request.getRackLocation()));
        }
        if (request.getCategory() != null) {
            item.setCategory(blankToNull(request.getCategory()));
        }
        if (request.getSellingPriceMinor() != null) {
            item.setSellingPriceMinor(request.getSellingPriceMinor());
        }
        if (request.getAverageUnitCostMinor() != null) {
            item.setAverageUnitCostMinor(request.getAverageUnitCostMinor());
        }

        return toResponse(itemRepository.saveAndFlush(item));
    }

    @Override
    public InventoryItemResponse getItem(Long id, Long garageId) {

        Long scoped = garageScope.resolveGarageId(garageScope.principal(), garageId);

        InventoryItem item = itemRepository.findByIdAndGarageId(id, scoped)
                .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

        BigDecimal consumed = usageRepository.sumRemainingByItemAndStatus(
                scoped, item.getId(), JobUsageStatus.CONSUMED);

        return InventoryItemViews.toResponse(item, supplierName(item),
                consumed == null ? BigDecimal.ZERO.setScale(QTY_SCALE) : scale(consumed));
    }

    @Override
    public Page<InventoryItemResponse> listItems(
            Long garageId, String search, String filter, boolean includeInactive,
            int page, int size) {

        return listItems(garageId, search, filter, includeInactive, null, null, page, size);
    }

    @Override
    public Page<InventoryItemResponse> listItems(
            Long garageId, String search, String filter, boolean includeInactive,
            Long supplierId, String category, int page, int size) {

        Long scoped = garageScope.resolveGarageId(garageScope.principal(), garageId);

        String needle = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        String mode = filter == null ? "ALL" : filter.trim().toUpperCase(Locale.ROOT);

        Specification<InventoryItem> spec = (root, query, cb) -> {

            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("garageId"), scoped));

            if (!includeInactive) {
                predicates.add(cb.isTrue(root.get("active")));
            }

            if (!needle.isEmpty()) {
                String like = "%" + needle.replace("%", "").replace("_", "") + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like),
                        cb.like(cb.lower(cb.coalesce(root.<String>get("partNumber"), "")), like),
                        cb.like(cb.lower(cb.coalesce(root.<String>get("barcodeValue"), "")), like)));
            }

            if (supplierId != null) {
                predicates.add(cb.equal(root.get("supplierId"), supplierId));
            }

            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("category")), category.trim().toLowerCase(Locale.ROOT)));
            }

            if ("NO_BARCODE".equals(mode)) {
                predicates.add(cb.or(
                        cb.isNull(root.get("barcodeValue")),
                        cb.isFalse(root.get("barcodeEnabled"))));
            }

            if ("OUT".equals(mode)) {
                predicates.add(cb.lessThanOrEqualTo(root.<BigDecimal>get("quantity"), BigDecimal.ZERO));
            } else if ("LOW".equals(mode)) {
                predicates.add(cb.greaterThan(root.<BigDecimal>get("quantity"), BigDecimal.ZERO));
                predicates.add(cb.lessThanOrEqualTo(
                        root.<BigDecimal>get("quantity"), root.<BigDecimal>get("reorderLevel")));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Pageable pageable = PageRequest.of(
                Math.max(page, 0), clampSize(size), Sort.by("name").ascending().and(Sort.by("id")));

        Page<InventoryItem> items = itemRepository.findAll(spec, pageable);
        Map<Long, String> suppliers = InventoryItemViews.supplierNames(supplierRepository, items.getContent());

        return items.map(i -> InventoryItemViews.toResponse(
                i, i.getSupplierId() == null ? null : suppliers.get(i.getSupplierId()), null));
    }

    @Override
    public InventorySummaryResponse getSummary(Long garageId) {
        return getSummary(garageId, false);
    }

    @Override
    public InventorySummaryResponse getSummary(Long garageId, boolean allGarages) {

        List<Long> garageIds = scopeResolver.resolve(garageId, allGarages);

        long total = 0;
        long low = 0;
        long out = 0;

        for (Long id : garageIds) {
            total += itemRepository.countByGarageIdAndActiveTrue(id);
            low += itemRepository.countLowStock(id);
            out += itemRepository.countOutOfStock(id);
        }

        BigDecimal stockValue = itemRepository.sumStockValue(garageIds);
        BigDecimal inProgressQty = itemRepository.sumInProgressQuantity(garageIds);

        long inProgressValue = 0;
        for (InventoryJobUsage u : usageRepository.findByGarageIdInAndStatus(garageIds, JobUsageStatus.IN_PROGRESS)) {
            Long v = InventoryStockLedger.value(u.remaining(), u.getUnitCostSnapshotMinor());
            if (v != null) {
                inProgressValue += v;
            }
        }

        return InventorySummaryResponse.builder()
                .totalActiveItems(total)
                .lowStockCount(low)
                .outOfStockCount(out)
                .stockValueMinor(stockValue == null ? 0L
                        : stockValue.setScale(0, RoundingMode.HALF_UP).longValueExact())
                .itemsWithoutCost(itemRepository.countWithoutCost(garageIds))
                .inProgressQty(inProgressQty == null ? BigDecimal.ZERO.setScale(QTY_SCALE) : scale(inProgressQty))
                .inProgressValueMinor(inProgressValue)
                .itemsWithoutBarcode(itemRepository.countWithoutBarcode(garageIds))
                .garageIds(garageIds)
                .build();
    }

    // ------------------------------------------------------------------
    // Movements
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public InventoryItemResponse recordMovement(Long itemId, StockMovementRequest request) {
        return recordMovement(itemId, request, null);
    }

    @Override
    @Transactional
    public InventoryItemResponse recordMovement(
            Long itemId, StockMovementRequest request, String idempotencyKeyHeader) {

        GarageUserPrincipal principal = garageScope.principal();
        Long garageId = garageScope.resolveGarageId(principal, null);

        String key = InventoryStockLedger.key(idempotencyKeyHeader, request.getIdempotencyKey());
        String operation = "MOVEMENT_ITEM_" + itemId;

        // Row lock: concurrent movements on the same part serialise, so the
        // balance check below is race-free and stock can never go negative.
        InventoryItem item = itemRepository.findByIdAndGarageIdForUpdate(itemId, garageId)
                .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

        // Retried request (same key): stock was already moved - return the current state, never move it twice.
        if (ledger.replay(garageId, key, operation).isPresent()) {
            return toResponse(item);
        }

        if (!item.isActive()) {
            throw new BusinessException("This part is inactive. Reactivate it before moving stock.");
        }

        BigDecimal quantity = scale(request.getQuantity());
        StockMovementType type = request.getType();
        String reason = request.getReason() == null || request.getReason().isBlank()
                ? null : request.getReason().trim();

        switch (type) {
            case STOCK_IN, STOCK_OUT -> {
                if (quantity.signum() <= 0) {
                    throw new BusinessException("Quantity must be greater than zero.");
                }
            }
            case ADJUSTMENT -> {
                if (quantity.signum() == 0) {
                    throw new BusinessException("An adjustment cannot be zero.");
                }
                if (reason == null) {
                    throw new BusinessException("A reason is required for a stock adjustment.");
                }
            }
        }

        JobCard jobCard = null;

        if (request.getJobCardNumber() != null && !request.getJobCardNumber().isBlank()) {

            if (type != StockMovementType.STOCK_OUT) {
                throw new BusinessException("Only issued stock can be linked to a job card.");
            }

            jobCard = jobCardRepository.findByJobCardNumber(request.getJobCardNumber().trim())
                    .filter(jc -> jc.getGarage() != null && garageId.equals(jc.getGarage().getId()))
                    .orElseThrow(() -> new BusinessException("Job card not found for this garage."));
        }

        StockReferenceType referenceType = manualReferenceType(request.getReferenceType(), type, quantity);

        Long unitCost = null;

        if (request.getUnitCostMinor() != null) {

            if (type != StockMovementType.STOCK_IN) {
                throw new BusinessException("A unit cost can only be given for stock received.");
            }

            ledger.applyReceivedCost(item, quantity, request.getUnitCostMinor());
            unitCost = request.getUnitCostMinor();

        } else if (type == StockMovementType.STOCK_OUT || quantity.signum() < 0) {
            unitCost = item.getAverageUnitCostMinor();
        }

        StockMovement movement = ledger.apply(item, type, quantity, reason,
                jobCard == null ? null : jobCard.getId(), principal.getId(), referenceType, null, unitCost);

        ledger.remember(garageId, key, operation, movement.getId());

        return toResponse(item);
    }

    @Override
    public Page<StockMovementResponse> listMovements(
            Long garageId, Long itemId, StockMovementType type, String jobCardNumber,
            int page, int size) {

        Long scoped = garageScope.resolveGarageId(garageScope.principal(), garageId);

        Long jobCardId = null;

        if (jobCardNumber != null && !jobCardNumber.isBlank()) {
            jobCardId = jobCardRepository.findByJobCardNumber(jobCardNumber.trim())
                    .filter(jc -> jc.getGarage() != null && scoped.equals(jc.getGarage().getId()))
                    .map(JobCard::getId)
                    // Unknown / foreign job card: match nothing.
                    .orElse(-1L);
        }

        final Long jobCardFilter = jobCardId;

        Specification<StockMovement> spec = (root, query, cb) -> {

            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("garageId"), scoped));

            if (itemId != null) {
                predicates.add(cb.equal(root.get("item").get("id"), itemId));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            if (jobCardFilter != null) {
                predicates.add(cb.equal(root.get("jobCardId"), jobCardFilter));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Pageable pageable = PageRequest.of(
                Math.max(page, 0), clampSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));

        Page<StockMovement> movements = movementRepository.findAll(spec, pageable);

        Map<Long, String> userNames = userNames(movements.getContent());
        Map<Long, String> jobCardNumbers = jobCardNumbers(movements.getContent());

        return movements.map(m -> toMovementResponse(m, userNames, jobCardNumbers));
    }

    // ------------------------------------------------------------------
    // Photos
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public InventoryItemResponse uploadPhoto(Long itemId, MultipartFile file) {

        GarageUserPrincipal principal = garageScope.principal();
        Long garageId = garageScope.resolveGarageId(principal, null);

        InventoryItem item = itemRepository.findByIdAndGarageIdForUpdate(itemId, garageId)
                .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

        InventoryPhotoStore.StoredPhoto stored = photoStore.store(garageId, item.getId(), file);

        String previousPhoto = item.getPhotoObjectKey();
        String previousThumb = item.getThumbnailObjectKey();

        item.setPhotoObjectKey(stored.photoKey());
        item.setThumbnailObjectKey(stored.thumbnailKey());
        item.setPhotoUpdatedAt(LocalDateTime.now());

        itemRepository.saveAndFlush(item);

        if (previousPhoto != null && !previousPhoto.equals(stored.photoKey())) {
            photoStore.delete(previousPhoto);
        }
        if (previousThumb != null && !previousThumb.equals(stored.thumbnailKey())) {
            photoStore.delete(previousThumb);
        }

        return toResponse(item);
    }

    @Override
    public PhotoContent getPhoto(Long itemId, String size, Long garageId) {

        Long scoped = garageScope.resolveGarageId(garageScope.principal(), garageId);

        InventoryItem item = itemRepository.findByIdAndGarageId(itemId, scoped)
                .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

        boolean full = "full".equalsIgnoreCase(size);
        String key = full ? item.getPhotoObjectKey() : item.getThumbnailObjectKey();

        if (key == null) {
            throw new ResourceNotFoundException("This part has no photo.");
        }

        byte[] bytes;

        try {
            bytes = photoStore.read(key);
        } catch (RuntimeException e) {
            throw new ResourceNotFoundException("This part's photo is not available.");
        }

        return new PhotoContent(bytes, InventoryPhotoStore.contentTypeOf(bytes));
    }

    // ------------------------------------------------------------------
    // Barcodes and labels
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public InventoryItemResponse issueBarcode(Long itemId, boolean reissue) {

        GarageUserPrincipal principal = garageScope.principal();
        Long garageId = garageScope.resolveGarageId(principal, null);

        InventoryItem item = itemRepository.findByIdAndGarageIdForUpdate(itemId, garageId)
                .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

        if (item.hasBarcode() && !reissue) {
            return toResponse(item);
        }

        String previous = item.getBarcodeValue();

        // A new value every time: a disabled or replaced value is never reused, so old labels stay dead.
        item.setBarcodeValue(newBarcodeValue(garageId));
        item.setBarcodeEnabled(true);
        itemRepository.saveAndFlush(item);

        audit(AuditEventType.INVENTORY_BARCODE_CHANGED, item, Map.of(
                "action", previous == null ? "GENERATED" : "REISSUED",
                "barcode", item.getBarcodeValue()));

        return toResponse(item);
    }

    @Override
    @Transactional
    public InventoryItemResponse disableBarcode(Long itemId) {

        GarageUserPrincipal principal = garageScope.principal();
        Long garageId = garageScope.resolveGarageId(principal, null);

        InventoryItem item = itemRepository.findByIdAndGarageIdForUpdate(itemId, garageId)
                .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

        if (item.hasBarcode()) {
            item.setBarcodeEnabled(false);
            itemRepository.saveAndFlush(item);

            audit(AuditEventType.INVENTORY_BARCODE_CHANGED, item, Map.of(
                    "action", "DISABLED",
                    "barcode", item.getBarcodeValue()));
        }

        return toResponse(item);
    }

    @Override
    public InventoryItemResponse resolveBarcode(String value) {

        Long garageId = garageScope.resolveGarageId(garageScope.principal(), null);

        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);

        if (normalized.isEmpty() || normalized.length() > 32) {
            throw new ResourceNotFoundException("No item with this barcode in your garage.");
        }

        // Scoped to the caller's own garage: another garage's label resolves exactly like an unknown one.
        InventoryItem item = itemRepository.findByGarageIdAndBarcodeValueAndBarcodeEnabledTrue(garageId, normalized)
                .orElseThrow(() -> new ResourceNotFoundException("No item with this barcode in your garage."));

        return toResponse(item);
    }

    @Override
    public byte[] barcodePng(Long itemId, Long garageId) {

        Long scoped = garageScope.resolveGarageId(garageScope.principal(), garageId);

        InventoryItem item = itemRepository.findByIdAndGarageId(itemId, scoped)
                .orElseThrow(() -> new ResourceNotFoundException("Part not found."));

        if (!item.hasBarcode()) {
            throw new ResourceNotFoundException("This part has no barcode.");
        }

        return InventoryLabelRenderer.barcodePng(item.getBarcodeValue());
    }

    @Override
    public byte[] labelsPdf(List<Long> itemIds, int copies, Long garageId) {

        Long scoped = garageScope.resolveGarageId(garageScope.principal(), garageId);

        List<Long> ids = itemIds == null ? List.of()
                : itemIds.stream().filter(Objects::nonNull).distinct().toList();

        if (ids.isEmpty()) {
            throw new BusinessException("Choose at least one part to print.");
        }
        if (ids.size() > MAX_LABEL_ITEMS) {
            throw new BusinessException("Print at most " + MAX_LABEL_ITEMS + " parts at a time.");
        }
        if (copies < 1 || copies > MAX_LABEL_COPIES) {
            throw new BusinessException("Copies must be between 1 and " + MAX_LABEL_COPIES + ".");
        }

        Map<Long, InventoryItem> byId = itemRepository.findByGarageIdAndIdIn(scoped, ids).stream()
                .collect(Collectors.toMap(InventoryItem::getId, i -> i));

        String garageCode = garageRepository.findById(scoped).map(Garage::getGarageCode).orElse(null);

        List<InventoryLabelRenderer.Label> labels = ids.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .filter(InventoryItem::hasBarcode)
                .map(i -> new InventoryLabelRenderer.Label(
                        i.getBarcodeValue(), i.getName(), i.getPartNumber(), i.getUnit(), garageCode))
                .toList();

        if (labels.isEmpty()) {
            throw new BusinessException("None of the chosen parts has a barcode to print.");
        }
        if ((long) labels.size() * copies > MAX_LABELS) {
            throw new BusinessException("Print at most " + MAX_LABELS + " labels at a time.");
        }

        return InventoryLabelRenderer.labelsPdf(labels, copies);
    }

    /** A fresh, unique-in-garage value such as GST7K2M9PQ: opaque, never an id, price or quantity. */
    String newBarcodeValue(Long garageId) {

        for (int attempt = 0; attempt < 10; attempt++) {

            StringBuilder value = new StringBuilder(BARCODE_PREFIX);

            for (int i = 0; i < BARCODE_RANDOM_LENGTH; i++) {
                value.append(BARCODE_ALPHABET[RANDOM.nextInt(BARCODE_ALPHABET.length)]);
            }

            String candidate = value.toString();

            if (!itemRepository.existsByGarageIdAndBarcodeValue(garageId, candidate)) {
                return candidate;
            }
        }

        throw new BusinessException("Could not generate a unique barcode. Please try again.");
    }

    private void audit(AuditEventType type, InventoryItem item, Map<String, Object> metadata) {

        if (auditService == null) {
            return;
        }

        try {
            auditService.record(type, "INVENTORY_ITEM", item.getId(), item.getGarageId(), metadata);
        } catch (RuntimeException e) {
            // Audit is best-effort here; the change itself is the source of truth.
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Map<Long, String> userNames(Collection<StockMovement> movements) {

        Set<Long> ids = movements.stream()
                .map(StockMovement::getPerformedByUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (ids.isEmpty()) {
            return Map.of();
        }

        return userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, u ->
                        u.getLastName() == null || u.getLastName().isBlank()
                                ? u.getFirstName() : u.getFirstName() + " " + u.getLastName()));
    }

    private Map<Long, String> jobCardNumbers(Collection<StockMovement> movements) {

        Set<Long> ids = movements.stream()
                .map(StockMovement::getJobCardId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (ids.isEmpty()) {
            return Map.of();
        }

        return jobCardRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(JobCard::getId, JobCard::getJobCardNumber));
    }

    private InventoryItemResponse toResponse(InventoryItem i) {
        return InventoryItemViews.toResponse(i, supplierName(i), null);
    }

    private String supplierName(InventoryItem i) {

        if (i.getSupplierId() == null) {
            return null;
        }

        return supplierRepository.findById(i.getSupplierId()).map(InventorySupplier::getName).orElse(null);
    }

    private StockMovementResponse toMovementResponse(
            StockMovement m, Map<Long, String> userNames, Map<Long, String> jobCardNumbers) {

        return StockMovementResponse.builder()
                .id(m.getId())
                .itemId(m.getItem().getId())
                .itemName(m.getItem().getName())
                .partNumber(m.getItem().getPartNumber())
                .unit(m.getItem().getUnit())
                .type(m.getType().name())
                .quantity(m.getQuantity())
                .balanceAfter(m.getBalanceAfter())
                .reason(m.getReason())
                .jobCardNumber(m.getJobCardId() == null ? null : jobCardNumbers.get(m.getJobCardId()))
                .performedByUserId(m.getPerformedByUserId())
                .performedByName(m.getPerformedByUserId() == null
                        ? null : userNames.get(m.getPerformedByUserId()))
                .createdAt(m.getCreatedAt())
                .referenceType(m.getReferenceType() == null ? null : m.getReferenceType().name())
                .referenceId(m.getReferenceId())
                .unitCostSnapshotMinor(m.getUnitCostSnapshotMinor())
                .build();
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(QTY_SCALE, java.math.RoundingMode.HALF_UP);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Long validSupplierId(Long garageId, Long supplierId) {

        if (supplierId == null) {
            return null;
        }

        InventorySupplier supplier = supplierRepository.findByIdAndGarageId(supplierId, garageId)
                .orElseThrow(() -> new BusinessException("Supplier not found for this garage."));

        if (!supplier.isActive()) {
            throw new BusinessException("This supplier is inactive.");
        }

        return supplier.getId();
    }

    /** Manual movements may say MANUAL (default), COUNT or WASTAGE; the other references belong to their flows. */
    private static StockReferenceType manualReferenceType(String raw, StockMovementType type, BigDecimal quantity) {

        if (raw == null || raw.isBlank()) {
            return StockReferenceType.MANUAL;
        }

        StockReferenceType parsed;

        try {
            parsed = StockReferenceType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Unknown reference type.");
        }

        switch (parsed) {
            case MANUAL, COUNT -> {
                return parsed;
            }
            case WASTAGE -> {
                boolean reduces = type == StockMovementType.STOCK_OUT
                        || (type == StockMovementType.ADJUSTMENT && quantity.signum() < 0);
                if (!reduces) {
                    throw new BusinessException("Wastage can only reduce stock.");
                }
                return parsed;
            }
            default -> throw new BusinessException(
                    "Receipts and job-card usage have their own screens; use them instead.");
        }
    }

    private static String normalizePartNumber(String partNumber) {
        return partNumber == null || partNumber.isBlank()
                ? null : partNumber.trim().toUpperCase(Locale.ROOT);
    }

    private static int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }
}
