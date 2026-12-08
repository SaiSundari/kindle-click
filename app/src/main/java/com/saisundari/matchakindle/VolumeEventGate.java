package com.saisundari.matchakindle;

/** Invalidates volume callbacks queued before a session enable/disable or Activity teardown. */
final class VolumeEventGate {
    private volatile long generation;
    private volatile boolean enabled;

    synchronized void setEnabled(final boolean enabled) {
        if (this.enabled != enabled) {
            this.enabled = enabled;
            generation++;
        }
    }

    long token() { return generation; }

    boolean accepts(final long token) { return enabled && token == generation; }
}
