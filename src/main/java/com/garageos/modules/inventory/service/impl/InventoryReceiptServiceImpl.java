package com.garageos.modules.inventory.service.impl;

import com.garageos.core.enums.inventory.ReceiptStatus;
import com.garageos.core.enums.inventory.StockMovementType;
import com.garageos.core.enums.inventory.StockReferenceType;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.inventory.dto.request.CreateReceiptRequest;
import com.garageos.modules.inventory.dto.response.ReceiptResponse;
import com.garageos.modules.inventory.entity.InventoryItem;
import com.garageos.modules.inventory.entity.InventoryReceipt;
import com.garageos.modules.inventory.entity.InventoryReceiptLine;
import com.garageos.modules.inventory.entity.InventorySupplier;
import com.garageos.modules.inventory.repository.InventoryItemRepository;
import com.garageos.modules.inventory.repository.InventoryReceiptLineRepository;
import com.garageos.modules.inventory.repository.InventoryReceiptRepository;
import com.garageos.modules.inventory.repository.InventorySupplierRepository;
import com.garageos.modules.inventory.service.InventoryReceiptService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Stock-in receipts. Posting writes one STOCK_IN per line (reference RECEIPT, the line id) and updates the item's
 * weighted-average cost, under the receipt row lock so a receipt is posted exactly once.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InventoryReceiptServiceImpl implements InventoryReceiptService {

    static final String OPERATION = "RECEIPT_CREATE";

    private final InventoryReceiptRepository receiptRepository;
    private final InventoryReceiptLineRepository lineRepository;
    private final InventoryItemRepository itemRepository;
    private final InventorySupplierRepository supplierRepository;
    private final UserRepository userRepository;
    private final InventoryStockLedger ledger;
    private final GarageScope garageScope;

    @Override
    @Transactional
    public ReceiptResponse create(CreateReceiptRequest request, String idempotencyKeyHeader) {

        GarageUserPrincipal principal = garageScope.principal();
        Long garageId = garageScope.resolveGarageId(principal, null);

        String key = InventoryStockLedger.key(idempotencyKeyHeader, request.getIdempotencyKey());

        Optional<Long> replay = ledger.replay(garageId, key, OPERATION);

        if (replay.isPresent()) {
            return get(replay.get());
        }

        if (request.getSupplierId() != null) {
            InventorySupplier supplier = supplierRepository.findByIdAndGarageId(request.getSupplierId(), garageId)
                    .orElseThrow(() -> new BusinessException("Supplier not found for this garage."));
            if (!supplier.isActive()) {
                throw new BusinessException("This supplier is inactive.");
            }
        }

        Set<Long> itemIds = request.getLines().stream()
                .map(CreateReceiptRequest.Line::getItemId)
                .collect(Collectors.toSet());

        Map<Long, InventoryItem> items = itemRepository.findByGarageIdAndIdIn(garageId, itemIds).stream()
                .collect(Collectors.toMap(InventoryItem::getId, i -> i));

        if (items.size() != itemIds.size()) {
            throw new BusinessException("One or more parts were not found for this garage.");
        }

        InventoryReceipt receipt = new InventoryReceipt();
        receipt.setGarageId(garageId);
        receipt.setSupplierId(request.getSupplierId());
        receipt.setSupplierInvoiceNumber(blankToNull(request.getSupplierInvoiceNumber()));
        receipt.setReceivedAt(request.getReceivedAt() == null ? LocalDateTime.now() : request.getReceivedAt());
        receipt.setNotes(blankToNull(request.getNotes()));
        receipt.setStatus(ReceiptStatus.DRAFT);
        receipt.setCreatedByUserId(principal.getId());

        long total = 0;
        List<InventoryReceiptLine> lines = new ArrayList<>();

        for (CreateReceiptRequest.Line l : request.getLines()) {
            InventoryReceiptLine line = new InventoryReceiptLine();
            line.setItemId(l.getItemId());
            line.setQuantity(InventoryStockLedger.scale(l.getQuantity()));
            line.setUnitCostMinor(l.getUnitCostMinor());
            line.setLineTotalMinor(InventoryStockLedger.value(line.getQuantity(), l.getUnitCostMinor()));
            total = Math.addExact(total, line.getLineTotalMinor());
            lines.add(line);
        }

        receipt.setTotalCostMinor(total);
        receipt = receiptRepository.saveAndFlush(receipt);

        for (InventoryReceiptLine line : lines) {
            line.setReceiptId(receipt.getId());
        }
        lineRepository.saveAll(lines);

        ledger.remember(garageId, key, OPERATION, receipt.getId());

        if (Boolean.TRUE.equals(request.getPost())) {
            return post(receipt.getId());
        }

        return toResponse(receipt, lines);
    }

    @Override
    @Transactional
    public ReceiptResponse post(Long id) {

        GarageUserPrincipal principal = garageScope.principal();
        Long garageId = garageScope.resolveGarageId(principal, null);

        InventoryReceipt receipt = receiptRepository.findByIdAndGarageIdForUpdate(id, garageId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found."));

        List<InventoryReceiptLine> lines = lineRepository.findByReceiptIdOrderByIdAsc(receipt.getId());

        if (receipt.getStatus() == ReceiptStatus.POSTED) {
            // Exactly once: a second post (retry, double tap) changes nothing.
            return toResponse(receipt, lines);
        }

        if (lines.isEmpty()) {
            throw new BusinessException("A receipt needs at least one line.");
        }

        // Lock items in id order so two receipts touching the same parts cannot deadlock.
        List<InventoryReceiptLine> ordered = new ArrayList<>(lines);
        ordered.sort(Comparator.comparing(InventoryReceiptLine::getItemId).thenComparing(InventoryReceiptLine::getId));

        for (InventoryReceiptLine line : ordered) {

            InventoryItem item = itemRepository.findByIdAndGarageIdForUpdate(line.getItemId(), garageId)
                    .orElseThrow(() -> new BusinessException("A part on this receipt no longer exists."));

            if (!item.isActive()) {
                throw new BusinessException("\"" + item.getName() + "\" is inactive. Reactivate it before receiving.");
            }

            ledger.applyReceivedCost(item, line.getQuantity(), line.getUnitCostMinor());

            String reason = receipt.getSupplierInvoiceNumber() == null
                    ? "Receipt #" + receipt.getId()
                    : "Receipt #" + receipt.getId() + " (" + receipt.getSupplierInvoiceNumber() + ")";

            ledger.apply(item, StockMovementType.STOCK_IN, line.getQuantity(), reason, null, principal.getId(),
                    StockReferenceType.RECEIPT, line.getId(), line.getUnitCostMinor());
        }

        receipt.setStatus(ReceiptStatus.POSTED);
        receipt.setPostedAt(LocalDateTime.now());
        receipt.setPostedByUserId(principal.getId());
        receiptRepository.saveAndFlush(receipt);

        return toResponse(receipt, lines);
    }

    @Override
    public ReceiptResponse get(Long id) {

        Long garageId = garageScope.resolveGarageId(garageScope.principal(), null);

        InventoryReceipt receipt = receiptRepository.findByIdAndGarageId(id, garageId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found."));

        return toResponse(receipt, lineRepository.findByReceiptIdOrderByIdAsc(receipt.getId()));
    }

    @Override
    public Page<ReceiptResponse> list(ReceiptStatus status, int page, int size) {

        Long garageId = garageScope.resolveGarageId(garageScope.principal(), null);

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "receivedAt").and(Sort.by(Sort.Direction.DESC, "id")));

        Page<InventoryReceipt> receipts = status == null
                ? receiptRepository.findByGarageId(garageId, pageable)
                : receiptRepository.findByGarageIdAndStatus(garageId, status, pageable);

        List<Long> ids = receipts.getContent().stream().map(InventoryReceipt::getId).toList();

        Map<Long, List<InventoryReceiptLine>> linesByReceipt = ids.isEmpty() ? Map.of()
                : lineRepository.findByReceiptIdInOrderByIdAsc(ids).stream()
                .collect(Collectors.groupingBy(InventoryReceiptLine::getReceiptId));

        return receipts.map(r -> toResponse(r, linesByReceipt.getOrDefault(r.getId(), List.of())));
    }

    private ReceiptResponse toResponse(InventoryReceipt r, List<InventoryReceiptLine> lines) {

        Set<Long> itemIds = lines.stream().map(InventoryReceiptLine::getItemId).collect(Collectors.toSet());

        Map<Long, InventoryItem> items = itemIds.isEmpty() ? Map.of()
                : itemRepository.findByGarageIdAndIdIn(r.getGarageId(), itemIds).stream()
                .collect(Collectors.toMap(InventoryItem::getId, i -> i));

        String supplierName = r.getSupplierId() == null ? null
                : supplierRepository.findByIdAndGarageId(r.getSupplierId(), r.getGarageId())
                .map(InventorySupplier::getName).orElse(null);

        return ReceiptResponse.builder()
                .id(r.getId())
                .garageId(r.getGarageId())
                .supplierId(r.getSupplierId())
                .supplierName(supplierName)
                .supplierInvoiceNumber(r.getSupplierInvoiceNumber())
                .receivedAt(r.getReceivedAt())
                .status(r.getStatus().name())
                .notes(r.getNotes())
                .totalCostMinor(r.getTotalCostMinor())
                .currency("INR")
                .postedAt(r.getPostedAt())
                .postedByName(userName(r.getPostedByUserId()))
                .createdByName(userName(r.getCreatedByUserId()))
                .createdAt(r.getCreatedAt())
                .lines(lines.stream().map(l -> {
                    InventoryItem item = items.get(l.getItemId());
                    return ReceiptResponse.Line.builder()
                            .id(l.getId())
                            .itemId(l.getItemId())
                            .itemName(item == null ? null : item.getName())
                            .partNumber(item == null ? null : item.getPartNumber())
                            .unit(item == null ? null : item.getUnit())
                            .quantity(l.getQuantity())
                            .unitCostMinor(l.getUnitCostMinor())
                            .lineTotalMinor(l.getLineTotalMinor())
                            .build();
                }).toList())
                .build();
    }

    private String userName(Long userId) {

        if (userId == null) {
            return null;
        }

        return userRepository.findById(userId).map(InventoryReceiptServiceImpl::displayName).orElse(null);
    }

    static String displayName(User u) {
        return u.getLastName() == null || u.getLastName().isBlank()
                ? u.getFirstName() : u.getFirstName() + " " + u.getLastName();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
