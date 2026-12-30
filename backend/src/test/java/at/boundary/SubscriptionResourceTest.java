package at.boundary;

import com.stripe.param.InvoiceCreatePreviewParams;
import at.model.User;
import at.service.SubscriptionLimitService;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SubscriptionResourceTest {

    @Test
    void previewModelsTheSamePlanChangeThatWillBeAppliedToStripe() {
        var preview = SubscriptionResource.buildPlanChangePreviewDetails(
                "si_test", "price_school", 20L, 1797930000L);

        assertEquals(Boolean.FALSE, preview.getCancelAtPeriodEnd(),
                "The next invoice must include the renewed subscription, not a pending cancellation.");
        assertEquals(InvoiceCreatePreviewParams.SubscriptionDetails.ProrationBehavior.CREATE_PRORATIONS,
                preview.getProrationBehavior());
        assertEquals(1797930000L, preview.getProrationDate());
        assertEquals(1, preview.getItems().size());
        var item = preview.getItems().getFirst();
        assertEquals("si_test", item.getId());
        assertEquals("price_school", item.getPrice());
        assertEquals(20L, item.getQuantity());
    }
    @Test
    void pendingInvitationsBlockSeatReductionBelowReservedCapacity() {
        var resource = resourceWithUsage(2, 20, 1);
        var response = resource.validateSchoolCapacity(new User(), 20);
        assertEquals(409, response.getStatus());
        var body = (Map<?, ?>) response.getEntity();
        assertEquals("SCHOOL_CAPACITY_BELOW_USAGE", body.get("code"));
        assertEquals(21L, body.get("minimumSeats"));
        assertEquals(20L, body.get("schoolUsers"));
        assertEquals(1L, body.get("pendingSchoolUsers"));
        assertNull(resource.validateSchoolCapacity(new User(), 21));
    }

    @Test
    void removingLastReservationAllowsSeatReduction() {
        var resource = resourceWithUsage(2, 20, 0);
        assertNull(resource.validateSchoolCapacity(new User(), 20));
    }

    @Test
    void existingCollectionAndActiveMemberLimitsRemainEnforced() {
        for (var resource : new SubscriptionResource[]{
                resourceWithUsage(22, 19, 0),
                resourceWithUsage(2, 22, 0)}) {
            var response = resource.validateSchoolCapacity(new User(), 21);
            assertEquals(409, response.getStatus());
            assertEquals(22L, ((Map<?, ?>) response.getEntity()).get("minimumSeats"));
            assertNull(resource.validateSchoolCapacity(new User(), 22));
        }
    }

    @Test
    void minimumTwentySeatsRemainsEnforced() {
        var resource = resourceWithUsage(2, 1, 0);
        assertEquals(409, resource.validateSchoolCapacity(new User(), 19).getStatus());
        assertNull(resource.validateSchoolCapacity(new User(), 20));
    }

    private SubscriptionResource resourceWithUsage(long collections, long active, long pending) {
        var resource = new SubscriptionResource();
        resource.subscriptionLimitService = new SubscriptionLimitService() {
            @Override
            public long countOwnedCollections(UUID ownerId) {
                return collections;
            }

            @Override
            public long countTotalSchoolUsers(UUID ownerId) {
                return active;
            }

            @Override
            public long countPendingAdditionalSchoolUsers(UUID ownerId) {
                return pending;
            }
        };
        return resource;
    }
}
