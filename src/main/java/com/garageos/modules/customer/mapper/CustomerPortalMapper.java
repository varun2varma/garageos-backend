package com.garageos.modules.customer.mapper;

import com.garageos.modules.customer.dto.response.portal.CustomerEstimateResponse;
import com.garageos.modules.customer.dto.response.portal.CustomerInvoiceResponse;
import com.garageos.modules.customer.dto.response.portal.CustomerJobCardResponse;
import com.garageos.modules.customer.dto.response.portal.CustomerProfileResponse;
import com.garageos.modules.customer.dto.response.portal.CustomerVehicleResponse;
import com.garageos.modules.customer.entity.Customer;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.vehicle.entity.Vehicle;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface CustomerPortalMapper {

    @Mapping(target = "name", expression = "java(customer.getFullName())")
    CustomerProfileResponse toProfile(Customer customer);

    CustomerVehicleResponse toVehicle(Vehicle vehicle);

    @Mapping(target = "registrationNumber",
            source = "vehicle.registrationNumber")
    @Mapping(target = "garageId", source = "garage.id")
    CustomerJobCardResponse toJobCard(JobCard jobCard);

    @Mapping(target = "jobCardNumber",
            source = "jobCard.jobCardNumber")
    @Mapping(target = "garageId", source = "jobCard.garage.id")
    CustomerEstimateResponse toEstimate(Estimate estimate);

    @Mapping(target = "garageId",
            source = "estimate.jobCard.garage.id")
    @Mapping(target = "estimateNumber",
            source = "estimate.estimateNumber")
    @Mapping(
            target = "jobCardNumber",
            source = "estimate.jobCard.jobCardNumber"
    )
    // versionNumber, replacesInvoiceId and cancelledAt map by name; the replacement links need the job's other
    // invoices and are filled in by CustomerPortalServiceImpl. The cancel reason has no target on purpose.
    @Mapping(target = "replacesInvoiceNumber", ignore = true)
    @Mapping(target = "replacedByInvoiceId", ignore = true)
    @Mapping(target = "replacedByInvoiceNumber", ignore = true)
    @Mapping(target = "replacedByVersionNumber", ignore = true)
    CustomerInvoiceResponse toInvoice(Invoice invoice);

}