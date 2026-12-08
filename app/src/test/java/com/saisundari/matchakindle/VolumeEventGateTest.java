package com.saisundari.matchakindle;

import org.junit.Test;
import static org.junit.Assert.*;

public final class VolumeEventGateTest {
    @Test public void invalidatesQueuedEventsWhenDisabledOrReenabled() {
        final VolumeEventGate gate = new VolumeEventGate();
        gate.setEnabled(true);
        final long queuedBeforePause = gate.token();
        assertTrue(gate.accepts(queuedBeforePause));
        gate.setEnabled(false);
        gate.setEnabled(true);
        assertFalse(gate.accepts(queuedBeforePause));
        assertTrue(gate.accepts(gate.token()));
    }

    @Test public void rejectsEventsAfterTeardown() {
        final VolumeEventGate gate = new VolumeEventGate();
        gate.setEnabled(true);
        final long queued = gate.token();
        gate.setEnabled(false);
        assertFalse(gate.accepts(queued));
    }
}
