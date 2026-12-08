package jp.kshoji.blehid;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.Queue;
import java.util.UUID;

/** Queues reports for the Centrals subscribed at enqueue time and invalidates work on lifecycle changes. */
final class InputReportQueue {
    static final class PendingReport {
        final byte[] value;
        final Set<String> recipients;
        final long generation;

        PendingReport(final byte[] value, final Set<String> recipients, final long generation) {
            this.value = value.clone();
            this.recipients = new HashSet<>(recipients);
            this.generation = generation;
        }
    }

    private final SubscriptionRegistry subscriptions;
    private final UUID characteristic;
    private final Queue<PendingReport> queue = new ConcurrentLinkedQueue<>();
    private long generation;
    private boolean stopped;

    InputReportQueue(final SubscriptionRegistry subscriptions, final UUID characteristic) {
        this.subscriptions = subscriptions;
        this.characteristic = characteristic;
    }

    synchronized boolean offer(final byte[] value) {
        if (stopped || value == null || value.length == 0
                || !GattRequestRules.isValidValueLength(value.length)) return false;
        final Set<String> recipients = subscriptions.addresses(characteristic);
        if (recipients.isEmpty()) return false;
        queue.offer(new PendingReport(value, recipients, generation));
        return true;
    }

    PendingReport poll() { return queue.poll(); }

    synchronized boolean canDeliver(final PendingReport report) {
        return !stopped && report != null && report.generation == generation
                && !subscriptions.activeAddresses(characteristic, report.recipients).isEmpty();
    }

    synchronized void subscriptionsChanged() {
        generation++;
        if (subscriptions.addresses(characteristic).isEmpty()) queue.clear();
    }

    synchronized void stop() {
        stopped = true;
        generation++;
        queue.clear();
    }
}
