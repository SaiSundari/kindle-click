package jp.kshoji.blehid;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Per-Central CCCD state. Android's descriptor value is shared by all Centrals. */
final class SubscriptionRegistry {
    private final Map<UUID, Set<String>> subscribers = new HashMap<>();
    private boolean stopped;

    synchronized boolean set(final UUID characteristic, final String address, final boolean enabled) {
        if (stopped) return false;
        Set<String> devices = subscribers.get(characteristic);
        if (enabled) {
            if (devices == null) {
                devices = new HashSet<>();
                subscribers.put(characteristic, devices);
            }
            return devices.add(address);
        }
        if (devices == null) return false;
        final boolean removed = devices.remove(address);
        if (devices.isEmpty()) subscribers.remove(characteristic);
        return removed;
    }

    synchronized boolean contains(final UUID characteristic, final String address) {
        final Set<String> devices = subscribers.get(characteristic);
        return devices != null && devices.contains(address);
    }

    synchronized Set<String> addresses(final UUID characteristic) {
        final Set<String> devices = subscribers.get(characteristic);
        return devices == null ? Collections.<String>emptySet()
                : Collections.unmodifiableSet(new HashSet<>(devices));
    }

    synchronized Set<String> activeAddresses(final UUID characteristic, final Set<String> recipients) {
        final Set<String> current = subscribers.get(characteristic);
        if (current == null) return Collections.emptySet();
        if (recipients == null) return Collections.unmodifiableSet(new HashSet<>(current));
        final Set<String> active = new HashSet<>(current);
        active.retainAll(recipients);
        return Collections.unmodifiableSet(active);
    }

    synchronized void removeDevice(final String address) {
        for (final Set<String> devices : subscribers.values()) devices.remove(address);
        final Iterator<Map.Entry<UUID, Set<String>>> iterator = subscribers.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().isEmpty()) iterator.remove();
        }
    }

    synchronized void clear() {
        stopped = true;
        subscribers.clear();
    }
}
