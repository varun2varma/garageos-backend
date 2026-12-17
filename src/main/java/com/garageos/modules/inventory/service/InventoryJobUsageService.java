package com.garageos.modules.inventory.service;

import com.garageos.modules.inventory.dto.request.JobUsageRequest;
import com.garageos.modules.inventory.dto.request.JobUsageReturnRequest;
import com.garageos.modules.inventory.dto.response.JobUsageResponse;
import com.garageos.modules.inventory.dto.response.OutstandingUsageResponse;

import java.util.List;

/**
 * Parts used on job cards: Available -> In progress (record) -> Consumed (the job's invoice is generated) or back
 * to Available (returned unused) / wastage (returned damaged).
 */
public interface InventoryJobUsageService {

    JobUsageResponse record(JobUsageRequest request, String idempotencyKeyHeader);

    JobUsageResponse returnUsage(Long usageId, JobUsageReturnRequest request, String idempotencyKeyHeader);

    /** By job card (id or number) or by item; at least one is required. */
    List<JobUsageResponse> list(Long jobCardId, String jobCardNumber, Long itemId);

    /** Every IN_PROGRESS usage in the scope (overview "parts in progress by job card"), oldest first, max 500. */
    List<JobUsageResponse> inProgress(Long garageId, boolean allGarages);

    /** Parts still In progress on a job card (warning before close / cancel; changes nothing). */
    OutstandingUsageResponse outstanding(Long jobCardId, String jobCardNumber);

    /**
     * Invoice generated for the job card: its IN_PROGRESS usage (net of returns and wastage) becomes CONSUMED and
     * is tied to {@code invoiceId}. Exactly once: a retry or a second call finds nothing IN_PROGRESS. Runs inside the
     * caller's (invoice) transaction. Returns the number of usage rows consumed.
     */
    int consumeForInvoice(Long jobCardId, Long invoiceId);

    /** The invoice was cancelled: exactly the usage it consumed goes back to IN_PROGRESS. Returns rows reverted. */
    int revertForInvoice(Long jobCardId, Long invoiceId);
}
