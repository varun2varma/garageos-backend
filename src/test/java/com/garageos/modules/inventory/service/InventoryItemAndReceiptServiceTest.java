package com.garageos.modules.inventory.service;

import com.garageos.core.enums.inventory.ReceiptStatus;
import com.garageos.core.enums.inventory.StockMovementType;
import com.garageos.core.enums.inventory.StockReferenceType;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.garage.repository.GarageRepository;
import com.garageos.modules.inventory.dto.request.CreateInventoryItemRequest;
import com.garageos.modules.inventory.dto.request.CreateReceiptRequest;
import com.garageos.modules.inventory.dto.request.StockMovementRequest;
import com.garageos.modules.inventory.dto.response.InventoryItemResponse;
import com.garageos.modules.inventory.dto.response.ReceiptResponse;
import com.garageos.modules.inventory.entity.InventoryItem;
import com.garageos.modules.inventory.entity.InventoryReceipt;
import com.garageos.modules.inventory.entity.InventoryReceiptLine;
import com.garageos.modules.inventory.pdf.InventoryLabelRenderer;
import com.garageos.modules.inventory.repository.InventoryReceiptLineRepository;
import com.garageos.modules.inventory.repository.InventoryReceiptRepository;
import com.garageos.modules.inventory.repository.InventorySupplierRepository;
import com.garageos.modules.inventory.service.impl.InventoryPhotoStore;
import com.garageos.modules.inventory.service.impl.InventoryReceiptServiceImpl;
import com.garageos.modules.inventory.service.impl.InventoryScopeResolver;
import com.garageos.modules.inventory.service.impl.InventoryServiceImpl;
import com.garageos.modules.inventory.service.impl.InventoryStockLedger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static com.garageos.modules.inventory.service.InventoryFakes.GARAGE;
import static com.garageos.modules.inventory.service.InventoryFakes.OTHER_GARAGE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InventoryItemAndReceiptServiceTest {

    private InventoryFakes f;
    private InventoryServiceImpl items;
    private InventoryReceiptServiceImpl receipts;

    private final InventorySupplierRepository suppliers = mock(InventorySupplierRepository.class);
    private final GarageRepository garages = mock(GarageRepository.class);
    private final InventoryReceiptRepository receiptRepository = mock(InventoryReceiptRepository.class);
    private final InventoryReceiptLineRepository lineRepository = mock(InventoryReceiptLineRepository.class);

    private final Map<Long, InventoryReceipt> receiptRows = new HashMap<>();
    private final List<InventoryReceiptLine> lineRows = new ArrayList<>();

    @BeforeEach
    void setUp() {
        f = new InventoryFakes();
        f.principal = InventoryFakes.principal(5L, GARAGE, "INVENTORY_MANAGER");

        items = new InventoryServiceImpl(f.itemRepository, f.movementRepository, f.jobCardRepository,
                f.userRepository, f.garageScope, suppliers, f.usageRepository, garages, f.ledger,
                mock(InventoryPhotoStore.class), new InventoryScopeResolver(f.garageScope));

        receipts = new InventoryReceiptServiceImpl(receiptRepository, lineRepository, f.itemRepository, suppliers,
                f.userRepository, f.ledger, f.garageScope);

        Garage garage = new Garage();
        garage.setId(GARAGE);
        garage.setGarageCode("GRG01");
        lenient().when(garages.findById(GARAGE)).thenReturn(Optional.of(garage));
        lenient().when(suppliers.findById(anyLong())).thenReturn(Optional.empty());

        lenient().when(f.itemRepository.findByGarageIdAndBarcodeValueAndBarcodeEnabledTrue(anyLong(), anyString()))
                .thenAnswer(i -> f.items.values().stream()
                        .filter(it -> it.getGarageId().equals(i.getArgument(0))
                                && i.getArgument(1).equals(it.getBarcodeValue()) && it.isBarcodeEnabled())
                        .findFirst());
        lenient().when(f.itemRepository.existsByGarageIdAndBarcodeValue(anyLong(), anyString()))
                .thenAnswer(i -> f.items.values().stream().anyMatch(it -> it.getGarageId().equals(i.getArgument(0))
                        && i.getArgument(1).equals(it.getBarcodeValue())));
        lenient().when(f.itemRepository.saveAndFlush(any(InventoryItem.class))).thenAnswer(i -> {
            InventoryItem it = i.getArgument(0);
            if (it.getId() == null) {
                it.setId(f.ids.incrementAndGet());
            }
            f.items.put(it.getId(), it);
            return it;
        });

        lenient().when(receiptRepository.saveAndFlush(any(InventoryReceipt.class))).thenAnswer(i -> {
            InventoryReceipt r = i.getArgument(0);
            if (r.getId() == null) {
                r.setId(f.ids.incrementAndGet());
            }
            receiptRows.put(r.getId(), r);
            return r;
        });
        lenient().when(receiptRepository.findByIdAndGarageIdForUpdate(anyLong(), anyLong()))
                .thenAnswer(i -> Optional.ofNullable(receiptRows.get((Long) i.getArgument(0)))
                        .filter(r -> r.getGarageId().equals(i.getArgument(1))));
        lenient().when(receiptRepository.findByIdAndGarageId(anyLong(), anyLong()))
                .thenAnswer(i -> Optional.ofNullable(receiptRows.get((Long) i.getArgument(0)))
                        .filter(r -> r.getGarageId().equals(i.getArgument(1))));
        lenient().when(lineRepository.saveAll(any())).thenAnswer(i -> {
            for (Object o : (Iterable<?>) i.getArgument(0)) {
                InventoryReceiptLine l = (InventoryReceiptLine) o;
                l.setId(f.ids.incrementAndGet());
                lineRows.add(l);
            }
            return i.getArgument(0);
        });
        lenient().when(lineRepository.findByReceiptIdOrderByIdAsc(anyLong())).thenAnswer(i -> lineRows.stream()
                .filter(l -> l.getReceiptId().equals(i.getArgument(0))).toList());
    }

    // ---- barcodes ----

    @Test
    void newItemGetsAnOpaqueBarcodeByDefaultAndCanOptOut() {

        CreateInventoryItemRequest withCode = new CreateInventoryItemRequest();
        withCode.setName("Brake pad");
        withCode.setUnit("set");

        InventoryItemResponse created = items.createItem(withCode);

        assertThat(created.isHasBarcode()).isTrue();
        assertThat(created.getBarcodeValue()).matches("GST[2-9A-HJ-NP-Z]{7}");
        assertThat(created.getBarcodeImagePath()).isEqualTo("/inventory/items/" + created.getId() + "/barcode.png");

        CreateInventoryItemRequest common = new CreateInventoryItemRequest();
        common.setName("Cotton waste");
        common.setUnit("kg");
        common.setGenerateBarcode(false);

        InventoryItemResponse plain = items.createItem(common);

        assertThat(plain.isHasBarcode()).isFalse();
        assertThat(plain.getBarcodeValue()).isNull();
    }

    @Test
    void barcodeResolvesOnlyInsideTheCallersGarage() {

        InventoryItem mine = f.item(1L, GARAGE, "5", null);
        mine.setBarcodeValue("GST7K2M9PQ");
        InventoryItem theirs = f.item(2L, OTHER_GARAGE, "5", null);
        theirs.setBarcodeValue("GSTOTHER22");

        assertThat(items.resolveBarcode(" gst7k2m9pq ").getId()).isEqualTo(1L);

        assertThatThrownBy(() -> items.resolveBarcode("GSTOTHER22"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("No item with this barcode in your garage");
    }

    @Test
    void disabledBarcodeNoLongerResolvesAndReissueGivesANewValue() {

        InventoryItem item = f.item(1L, GARAGE, "5", null);
        item.setBarcodeValue("GST7K2M9PQ");

        items.disableBarcode(1L);
        assertThatThrownBy(() -> items.resolveBarcode("GST7K2M9PQ")).isInstanceOf(ResourceNotFoundException.class);

        InventoryItemResponse reissued = items.issueBarcode(1L, false);
        assertThat(reissued.isHasBarcode()).isTrue();
        assertThat(reissued.getBarcodeValue()).isNotEqualTo("GST7K2M9PQ");
    }

    @Test
    void labelPdfAndBarcodePngAreRendered() throws Exception {

        InventoryItem a = f.item(1L, GARAGE, "5", null);
        a.setBarcodeValue("GST7K2M9PQ");
        InventoryItem b = f.item(2L, GARAGE, "5", null);   // no barcode: skipped

        byte[] pdf = items.labelsPdf(List.of(1L, 2L), 3, null);

        assertThat(pdf.length).isGreaterThan(1000);
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        byte[] png = items.barcodePng(1L, null);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(image).isNotNull();
        assertThat(image.getWidth()).isGreaterThan(100);

        assertThatThrownBy(() -> items.labelsPdf(List.of(2L), 1, null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> items.labelsPdf(List.of(1L), 0, null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void labelSheetRendererHandlesManyLabels() {

        List<InventoryLabelRenderer.Label> labels = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            labels.add(new InventoryLabelRenderer.Label("GSTAAAA" + (100 + i), "Oil filter " + i, "OF-" + i,
                    "pcs", "GRG01"));
        }

        byte[] pdf = InventoryLabelRenderer.labelsPdf(labels, 2);

        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(pdf.length).isGreaterThan(5000);
    }

    // ---- weighted average cost ----

    @Test
    void weightedAverageCost() {

        // 10 on hand at Rs 100, receive 30 at Rs 120 -> (1000 + 3600) / 40 = Rs 115
        assertThat(InventoryStockLedger.weightedAverage(new BigDecimal("10"), 10_000L, new BigDecimal("30"), 12_000L))
                .isEqualTo(11_500L);
        // No previous cost: the received cost becomes the average.
        assertThat(InventoryStockLedger.weightedAverage(new BigDecimal("10"), null, new BigDecimal("5"), 9_900L))
                .isEqualTo(9_900L);
        // Empty shelf: previous average is irrelevant.
        assertThat(InventoryStockLedger.weightedAverage(BigDecimal.ZERO, 5_000L, new BigDecimal("2"), 7_000L))
                .isEqualTo(7_000L);
        // Rounds half-up to the paisa: (1*100 + 2*101) / 3 = 100.67 -> 101
        assertThat(InventoryStockLedger.weightedAverage(BigDecimal.ONE, 100L, new BigDecimal("2"), 101L))
                .isEqualTo(101L);
    }

    @Test
    void postingAReceiptStocksInOnceAndUpdatesTheAverageCost() {

        InventoryItem filter = f.item(1L, GARAGE, "10", 10_000L);

        CreateReceiptRequest.Line line = new CreateReceiptRequest.Line();
        line.setItemId(1L);
        line.setQuantity(new BigDecimal("30"));
        line.setUnitCostMinor(12_000L);

        CreateReceiptRequest request = new CreateReceiptRequest();
        request.setLines(List.of(line));
        request.setSupplierInvoiceNumber("INV-77");

        ReceiptResponse draft = receipts.create(request, "rcpt-1");
        assertThat(draft.getStatus()).isEqualTo("DRAFT");
        assertThat(draft.getTotalCostMinor()).isEqualTo(360_000L);
        assertThat(filter.getQuantity()).isEqualByComparingTo("10");

        ReceiptResponse posted = receipts.post(draft.getId());
        assertThat(posted.getStatus()).isEqualTo(ReceiptStatus.POSTED.name());
        assertThat(filter.getQuantity()).isEqualByComparingTo("40");
        assertThat(filter.getAverageUnitCostMinor()).isEqualTo(11_500L);
        assertThat(f.movements).singleElement().satisfies(m -> {
            assertThat(m.getType()).isEqualTo(StockMovementType.STOCK_IN);
            assertThat(m.getReferenceType()).isEqualTo(StockReferenceType.RECEIPT);
            assertThat(m.getUnitCostSnapshotMinor()).isEqualTo(12_000L);
        });

        // Posting again (double tap / retry) and replaying the create key change nothing.
        receipts.post(draft.getId());
        ReceiptResponse replay = receipts.create(request, "rcpt-1");

        assertThat(replay.getId()).isEqualTo(draft.getId());
        assertThat(filter.getQuantity()).isEqualByComparingTo("40");
        assertThat(f.movements).hasSize(1);
        assertThat(receiptRows).hasSize(1);
    }

    // ---- manual movements stay as before, now idempotent ----

    @Test
    void manualMovementWithSameKeyIsAppliedOnceAndStockNeverGoesNegative() {

        InventoryItem item = f.item(1L, GARAGE, "2", null);

        StockMovementRequest out = new StockMovementRequest();
        out.setType(StockMovementType.STOCK_OUT);
        out.setQuantity(new BigDecimal("1"));

        items.recordMovement(1L, out, "mv-1");
        items.recordMovement(1L, out, "mv-1");

        assertThat(item.getQuantity()).isEqualByComparingTo("1");
        assertThat(f.movements).hasSize(1);
        assertThat(f.movements.get(0).getReferenceType()).isEqualTo(StockReferenceType.MANUAL);

        StockMovementRequest tooMuch = new StockMovementRequest();
        tooMuch.setType(StockMovementType.STOCK_OUT);
        tooMuch.setQuantity(new BigDecimal("5"));

        assertThatThrownBy(() -> items.recordMovement(1L, tooMuch, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Insufficient stock");
        assertThat(item.getQuantity()).isEqualByComparingTo("1");
    }
}
