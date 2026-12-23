package at.boundary;

import com.stripe.param.InvoiceCreatePreviewParams;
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
}
