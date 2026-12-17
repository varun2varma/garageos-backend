package com.garageos.modules.inventory.service;

import com.garageos.modules.inventory.dto.response.ConsumptionReportResponse;
import com.garageos.modules.inventory.dto.response.ValuationReportResponse;

import java.time.LocalDate;

public interface InventoryReportService {

    /** Consumed (invoiced) usage and wastage in [from, to] (default: the last 30 days), by item and by job. */
    ConsumptionReportResponse consumption(LocalDate from, LocalDate to, Long garageId, boolean allGarages);

    /** Shelf stock at weighted-average cost plus in-progress usage at its cost snapshot. */
    ValuationReportResponse valuation(Long garageId, boolean allGarages);
}
