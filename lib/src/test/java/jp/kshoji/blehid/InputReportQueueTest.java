package jp.kshoji.blehid;

import org.junit.Test;
import java.util.UUID;
import static org.junit.Assert.*;

public final class InputReportQueueTest {
    private static final UUID INPUT = UUID.randomUUID();

    @Test public void queuesOnlyForCurrentRecipientsAndNeverForLateSubscribers() {
        final SubscriptionRegistry subscriptions = new SubscriptionRegistry();
        final InputReportQueue queue = new InputReportQueue(subscriptions, INPUT);
        assertFalse(queue.offer(new byte[]{1}));
        subscriptions.set(INPUT, "old-central", true);
        assertTrue(queue.offer(new byte[]{7}));
        final InputReportQueue.PendingReport pending = queue.poll();
        subscriptions.removeDevice("old-central");
        subscriptions.set(INPUT, "new-central", true);
        queue.subscriptionsChanged();
        assertFalse(queue.canDeliver(pending));
    }

    @Test public void disconnectedRecipientsAndStoppedPeripheralCannotReceiveQueuedReports() {
        final SubscriptionRegistry subscriptions = new SubscriptionRegistry();
        final InputReportQueue queue = new InputReportQueue(subscriptions, INPUT);
        subscriptions.set(INPUT, "central-a", true);
        subscriptions.set(INPUT, "central-b", true);
        assertTrue(queue.offer(new byte[]{7}));
        final InputReportQueue.PendingReport pending = queue.poll();
        subscriptions.removeDevice("central-a");
        assertFalse(subscriptions.activeAddresses(INPUT, pending.recipients).contains("central-a"));
        assertTrue(subscriptions.activeAddresses(INPUT, pending.recipients).contains("central-b"));
        queue.stop();
        assertFalse(queue.canDeliver(pending));
        assertFalse(queue.offer(new byte[]{8}));
    }

    @Test public void invalidatesPendingReportsWhenSubscriptionStateChanges() {
        final SubscriptionRegistry subscriptions = new SubscriptionRegistry();
        final InputReportQueue queue = new InputReportQueue(subscriptions, INPUT);
        subscriptions.set(INPUT, "central-a", true);
        assertTrue(queue.offer(new byte[]{7}));
        final InputReportQueue.PendingReport pending = queue.poll();
        subscriptions.set(INPUT, "central-b", true);
        queue.subscriptionsChanged();
        assertFalse(queue.canDeliver(pending));
    }
}
