package jp.kshoji.blehid;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PeripheralTaskGateTest {
    @Test public void stopsDelayedPeripheralWorkIdempotently() {
        final PeripheralTaskGate gate = new PeripheralTaskGate();
        assertTrue(gate.isRunning());
        assertTrue(gate.stop());
        assertFalse(gate.isRunning());
        assertTrue(gate.isStopped());
        assertFalse(gate.stop());
    }
}
