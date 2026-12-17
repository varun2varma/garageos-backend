package com.garageos.support;

import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.EstimateType;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.modules.customer.entity.Customer;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimateitem.entity.EstimateItem;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.jobcard.entity.JobCard;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/** Small builders shared by the job-card revision workflow tests (V97-V99). */
public final class RevisionTestData {

    public static final long GARAGE_ID = 4L;
    public static final String CUSTOMER_MOBILE = "9000000001";

    private RevisionTestData() {
    }

    public static Garage garage() {
        Garage garage = new Garage();
        ReflectionTestUtils.setField(garage, "id", GARAGE_ID);
        garage.setGarageCode("G001");
        return garage;
    }

    public static Customer customer() {
        Customer customer = new Customer();
        ReflectionTestUtils.setField(customer, "id", 50L);
        customer.setMobileNumber(CUSTOMER_MOBILE);
        return customer;
    }

    public static JobCard jobCard(JobCardStatus status) {
        JobCard jobCard = new JobCard();
        ReflectionTestUtils.setField(jobCard, "id", 10L);
        jobCard.setJobCardNumber("G001-JC-2026-000010");
        jobCard.setGarage(garage());
        jobCard.setCustomer(customer());
        jobCard.setStatus(status);
        return jobCard;
    }

    public static Estimate estimate(long id, JobCard jobCard, EstimateType type, EstimateStatus status) {
        Estimate e = new Estimate();
        ReflectionTestUtils.setField(e, "id", id);
        e.setJobCard(jobCard);
        e.setEstimateType(type);
        e.setStatus(status);
        e.setEstimateNumber("G001-EST-2026-" + String.format("%06d", id));
        e.setSubtotal(BigDecimal.ZERO);
        e.setDiscount(BigDecimal.ZERO);
        e.setGst(BigDecimal.ZERO);
        e.setGrandTotal(BigDecimal.ZERO);
        return e;
    }

    public static EstimateItem item(long id, Estimate estimate, boolean selected) {
        EstimateItem item = new EstimateItem();
        ReflectionTestUtils.setField(item, "id", id);
        item.setEstimate(estimate);
        item.setDescription("line " + id);
        item.setItemType(com.garageos.core.enums.EstimateItemType.LABOUR);
        item.setQuantity(BigDecimal.ONE);
        item.setUnitPrice(new BigDecimal("100"));
        item.setTotalPrice(new BigDecimal("100"));
        item.setSelected(selected);
        return item;
    }

    public static GarageUserPrincipal principal(long userId, String... roles) {
        return new GarageUserPrincipal(userId, GARAGE_ID, "u" + userId, "x", "First", "Last", null,
                roles.length == 1 && roles[0].equals("CUSTOMER") ? CUSTOMER_MOBILE : "9111111111",
                false, null, Set.of(roles), Set.of(), List.of());
    }

    public static GarageUserPrincipal actAs(long userId, String... roles) {
        GarageUserPrincipal p = principal(userId, roles);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, List.of()));
        return p;
    }
}
