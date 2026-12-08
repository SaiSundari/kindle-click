package jp.kshoji.blehid;

import org.junit.Test;
import java.util.UUID;
import static org.junit.Assert.*;

public final class SubscriptionRegistryTest {
    private static final UUID INPUT = UUID.randomUUID();
    private static final UUID BATTERY = UUID.randomUUID();

    @Test public void enablesDisablesAndSeparatesSubscriptionsByCharacteristic() {
        final SubscriptionRegistry registry = new SubscriptionRegistry();
        assertTrue(registry.set(INPUT, "central-a", true));
        assertTrue(registry.contains(INPUT, "central-a"));
        assertFalse(registry.contains(BATTERY, "central-a"));
        assertTrue(registry.set(INPUT, "central-a", false));
        assertFalse(registry.contains(INPUT, "central-a"));
    }

    @Test public void disconnectAndTeardownRemoveSubscriptions() {
        final SubscriptionRegistry registry = new SubscriptionRegistry();
        registry.set(INPUT, "central-a", true);
        registry.set(BATTERY, "central-a", true);
        registry.set(INPUT, "central-b", true);
        registry.removeDevice("central-a");
        assertFalse(registry.contains(INPUT, "central-a"));
        assertFalse(registry.contains(BATTERY, "central-a"));
        assertTrue(registry.contains(INPUT, "central-b"));
        registry.clear();
        assertTrue(registry.addresses(INPUT).isEmpty());
    }

    @Test public void queuedReportDoesNotReachANewSubscriber() {
        final SubscriptionRegistry registry = new SubscriptionRegistry();
        registry.set(INPUT, "old-central", true);
        final java.util.Set<String> recipientsAtQueueTime = registry.addresses(INPUT);
        registry.removeDevice("old-central");
        registry.set(INPUT, "new-central", true);
        assertTrue(registry.activeAddresses(INPUT, recipientsAtQueueTime).isEmpty());
        assertTrue(registry.activeAddresses(INPUT, null).contains("new-central"));
    }
}
