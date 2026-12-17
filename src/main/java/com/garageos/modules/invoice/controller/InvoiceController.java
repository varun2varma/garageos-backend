package com.garageos.modules.invoice.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.modules.invoice.dto.request.CreateInvoiceRequest;
import com.garageos.modules.invoice.dto.response.InvoiceResponse;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.invoice.service.InvoicePdfService;
import com.garageos.modules.invoice.service.InvoiceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
public class InvoiceController {

    private final InvoiceService service;

    private final InvoicePdfService pdfService;

    /**
     * Locked operational-access decision: generating an invoice is an
     * OWNER/MANAGER/SERVICE_ADVISOR operational JobCard action.
     */
    private static final String INVOICE_OPERATIONAL_ROLES = """
            hasAnyRole(
                'MANAGER',
                'SERVICE_ADVISOR',
                'OWNER'
            )
            """;

    @PostMapping
    @PreAuthorize(INVOICE_OPERATIONAL_ROLES)
    public ResponseEntity<ApiResponse<InvoiceResponse>> createInvoice(
            @Valid @RequestBody CreateInvoiceRequest request) {

        return ApiResponseUtil.created(
                "Invoice created successfully.",
                service.createInvoice(request)
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<InvoiceResponse>> getInvoice(
            @PathVariable Long id) {

        return ApiResponseUtil.success(
                "Invoice fetched successfully.",
                service.getInvoice(id)
        );
    }

    /**
     * The lines billed on this invoice, exactly as snapshotted when it was issued (original estimate plus any
     * approved supplementary estimates). Read access is the same as GET /invoices/{id} and is enforced in the
     * service. An empty list means a legacy invoice issued before line snapshots existed.
     */
    @GetMapping("/{id}/items")
    public ResponseEntity<ApiResponse<java.util.List<com.garageos.modules.invoiceitem.dto.response.InvoiceItemResponse>>> getInvoiceItems(
            @PathVariable Long id) {

        return ApiResponseUtil.success(
                "Invoice items fetched successfully.",
                service.getInvoiceItems(id));
    }

    /**
     * Backend-generated tax-invoice PDF. Authorization (own-garage staff or
     * the owning customer) is enforced in InvoicePdfServiceImpl; branding
     * comes from the invoice's job card garage, never from the caller.
     */
    // No `produces` constraint on the mapping: a refusal (payment pending / not found) is JSON and must
    // reach every client; the success response sets application/pdf itself.
    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> getInvoicePdf(
            @AuthenticationPrincipal GarageUserPrincipal user,
            @PathVariable Long id) {

        InvoicePdfService.InvoicePdf pdf = pdfService.generate(user, id);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(pdf.fileName()).build().toString())
                .body(pdf.content());
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<InvoiceResponse>> getInvoiceByInvoiceNumber(
            @RequestParam String invoiceNumber) {

        return ApiResponseUtil.success(
                "Invoice fetched successfully.",
                service.getInvoiceByInvoiceNumber(invoiceNumber)
        );
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<InvoiceResponse>>> getAllInvoices(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String direction) {

        return ApiResponseUtil.success(
                "Invoices fetched successfully.",
                service.getAllInvoices(page, size, sortBy, direction)
        );
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'OWNER')")
    public ResponseEntity<ApiResponse<Void>> deleteInvoice(
            @PathVariable Long id) {

        service.deleteInvoice(id);

        return ApiResponseUtil.success(
                "Invoice deleted successfully."
        );
    }

    /**
     * Cancel an unpaid invoice with a mandatory reason (V99). The invoice is kept as CANCELLED, the job returns to
     * ready-for-invoice and a replacement can be generated (POST /workflow/{jobCardNumber}/invoice). Paid / partially
     * paid invoices are refused ("Use a refund or credit note"). Same roles that generate invoices, plus the
     * Accountant; tenant scope and role are re-checked in the service.
     */
    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('MANAGER', 'SERVICE_ADVISOR', 'OWNER', 'ACCOUNTANT')")
    public ResponseEntity<ApiResponse<InvoiceResponse>> cancelInvoice(
            @PathVariable Long id,
            @jakarta.validation.Valid @RequestBody com.garageos.modules.invoice.dto.request.CancelInvoiceRequest request) {

        return ApiResponseUtil.success(
                "Invoice cancelled.",
                service.cancelInvoice(id, request.getReason()));
    }

    /** Every invoice version of a job card, oldest first (staff of the garage, or its own customer). */
    @GetMapping("/job-card/{jobCardId}/history")
    public ResponseEntity<ApiResponse<java.util.List<InvoiceResponse>>> getInvoiceHistory(
            @PathVariable Long jobCardId) {

        return ApiResponseUtil.success(
                "Invoice history fetched successfully.",
                service.getInvoiceHistory(jobCardId));
    }
}