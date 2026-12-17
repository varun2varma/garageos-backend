package com.garageos.modules.invoice.service;

import com.garageos.modules.invoice.dto.request.CreateInvoiceRequest;
import com.garageos.modules.invoice.dto.response.InvoiceResponse;
import org.springframework.data.domain.Page;

public interface InvoiceService {

    InvoiceResponse createInvoice(CreateInvoiceRequest request);

    InvoiceResponse getInvoice(Long id);

    Page<InvoiceResponse> getAllInvoices(
            int page,
            int size,
            String sortBy,
            String direction);

//    InvoiceResponse updateInvoice(
//            Long id,
//            CreateInvoiceRequest request);

    void deleteInvoice(Long id);

    InvoiceResponse getInvoiceByInvoiceNumber(
            String invoiceNumber);

    InvoiceResponse generateInvoice(String jobCardNumber);
    InvoiceResponse acceptInvoice(String jobCardNumber);
    InvoiceResponse receivePayment(String jobCardNumber);
    InvoiceResponse generateInvoiceByEstimateId(Long estimateId);

    InvoiceResponse getInvoiceByJobCard(Long jobCardId);

    /** Cancels an unpaid invoice with a reason (V99); the job returns to READY_FOR_INVOICE for a replacement. */
    InvoiceResponse cancelInvoice(Long id, String reason);

    /** Every invoice version of a job card (cancelled ones and replacements), oldest first. */
    java.util.List<InvoiceResponse> getInvoiceHistory(Long jobCardId);

    /**
     * The lines snapshotted onto one invoice when it was issued (invoice_item), oldest first. Same read access as
     * {@link #getInvoice(Long)}. Empty for a legacy invoice issued before line snapshots existed.
     */
    java.util.List<com.garageos.modules.invoiceitem.dto.response.InvoiceItemResponse> getInvoiceItems(Long id);
}