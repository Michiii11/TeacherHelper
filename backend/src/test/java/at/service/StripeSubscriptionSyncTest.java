package at.service;

import at.enums.SubscriptionModel;
import at.enums.SubscriptionSource;
import at.enums.SubscriptionStatus;
import at.model.User;
import at.repository.UserRepository;
import com.stripe.model.Price;
import com.stripe.model.Subscription;
import com.stripe.model.SubscriptionItem;
import com.stripe.model.SubscriptionItemCollection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StripeSubscriptionSyncTest {
    private final UUID userId = UUID.randomUUID();
    private final User user = new User("qa", "qa@example.com");
    private StripeWebhookService sync;

    @BeforeEach
    void setUp() {
        user.setId(userId);
        sync = new StripeWebhookService();
        sync.stripePricePro = "price_pro";
        sync.stripePriceSchool = "price_school";
        sync.userRepository = new UserRepository() {
            @Override
            public User findById(UUID id) {
                return userId.equals(id) ? user : null;
            }
        };
    }

    private Subscription stripeSubscription(String priceId, long quantity, boolean cancelAtEnd, String status) {
        Price price = new Price();
        price.setId(priceId);
        SubscriptionItem item = new SubscriptionItem();
        item.setPrice(price);
        item.setQuantity(quantity);
        item.setCurrentPeriodStart(1797930000L);
        item.setCurrentPeriodEnd(1800608400L);
        SubscriptionItemCollection items = new SubscriptionItemCollection();
        items.setData(List.of(item));
        Subscription subscription = new Subscription();
        subscription.setId("sub_test");
        subscription.setCustomer("cus_test");
        subscription.setStatus(status);
        subscription.setCancelAtPeriodEnd(cancelAtEnd);
        subscription.setItems(items);
        return subscription;
    }

    @Test
    void planChangeCancelAndResumeImmediatelyUpdateTheLocalSubscription() {
        sync.syncSubscriptionForUser(userId, stripeSubscription("price_pro", 1, false, "active"));
        assertEquals(SubscriptionModel.PRO, user.getSubscriptionModel());
        assertEquals(SubscriptionStatus.ACTIVE, user.getSubscriptionStatus());
        assertEquals(SubscriptionSource.STRIPE, user.getSubscriptionSource());

        sync.syncSubscriptionForUser(userId, stripeSubscription("price_pro", 1, true, "active"));
        assertEquals(Boolean.TRUE, user.getCancelAtPeriodEnd());
        assertEquals(SubscriptionModel.PRO, user.getSubscriptionModel());

        sync.syncSubscriptionForUser(userId, stripeSubscription("price_school", 20, false, "active"));
        assertEquals(SubscriptionModel.SCHOOL, user.getSubscriptionModel());
        assertEquals(20, user.getSubscriptionSeats());
        assertEquals(Boolean.FALSE, user.getCancelAtPeriodEnd());

        sync.syncSubscriptionForUser(userId, stripeSubscription("price_school", 20, true, "active"));
        sync.syncSubscriptionForUser(userId, stripeSubscription("price_school", 20, false, "active"));
        assertEquals(Boolean.FALSE, user.getCancelAtPeriodEnd());
        assertEquals(20, user.getSubscriptionSeats());

        sync.syncSubscriptionForUser(userId, stripeSubscription("price_school", 20, false, "canceled"));
        assertEquals(SubscriptionModel.FREE, user.getSubscriptionModel());
        assertNull(user.getStripeSubscriptionId());
        assertNull(user.getSubscriptionSeats());
    }

    @Test
    void olderSubscriptionCannotOverwriteCurrentSubscription() {
        user.setStripeSubscriptionId("sub_newer");
        assertThrows(IllegalStateException.class, () ->
                sync.syncSubscriptionForUser(userId, stripeSubscription("price_pro", 1, false, "active")));
        assertEquals("sub_newer", user.getStripeSubscriptionId());
    }
}
