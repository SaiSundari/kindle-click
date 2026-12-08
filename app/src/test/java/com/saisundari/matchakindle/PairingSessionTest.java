package com.saisundari.matchakindle;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PairingSessionTest {
    private static final String A = "AA:BB:CC:DD:EE:01";
    private static final String B = "AA:BB:CC:DD:EE:02";
    private static final String C = "AA:BB:CC:DD:EE:03";
    @Test public void usesANewPrivatePreferenceNamespaceWithoutLegacyPairingKeys() {
        assertEquals("sais_matcha_kindle_private", PairingSession.PREFERENCES_NAME);
        assertEquals("pairing.approvedCentralAddress", PairingSession.KEY_APPROVED_ADDRESS);
        assertEquals("pairing.lastGattHandles", PairingSession.KEY_GATT_HANDLES);
        assertNotEquals("KindleClickActivity", PairingSession.PREFERENCES_NAME);
        assertNotEquals("kindleAddress", PairingSession.KEY_APPROVED_ADDRESS);
        assertNotEquals("kindleHandles", PairingSession.KEY_GATT_HANDLES);
        assertFalse(PairingSession.isValidAddress(null));
        assertFalse(PairingSession.isValidAddress("not-an-address"));
        assertTrue(PairingSession.isValidAddress("AA:BB:CC:DD:EE:FF"));
    }

    @Test public void firstLaunchHasNoEnrolledDeviceAndRejectsConnectionsUntilExplicitSetup() {
        final PairingSession session = new PairingSession(null);
        assertFalse(session.hasEnrolledDevice());
        assertFalse(session.isPairingArmed());
        assertFalse(session.allowConnection(A, PairingSession.BOND_NONE));
    }

    @Test public void malformedSavedAddressDoesNotBecomeAnEnrolledCentral() {
        final PairingSession session = new PairingSession("old-device-key");
        assertFalse(session.hasEnrolledDevice());
        assertFalse(session.allowConnection(A, PairingSession.BOND_BONDED));
    }

    @Test public void freshPairingRequiresObservedBondTransitionAndInputSubscription() {
        final PairingSession session = new PairingSession(null);
        session.beginFreshPairing();
        assertFalse(session.allowConnection(A, PairingSession.BOND_BONDED));
        assertTrue(session.allowConnection(A, PairingSession.BOND_NONE));
        assertFalse(session.onInputSubscribed(A));
        assertFalse(session.onBondStateChanged(A, PairingSession.BOND_BONDING));
        assertFalse(session.allowConnection(A, PairingSession.BOND_BONDED));
        assertTrue(session.onBondStateChanged(A, PairingSession.BOND_BONDED));
        assertEquals(A, session.enrolledAddress());
        assertFalse(session.isPairingArmed());
    }

    @Test public void bondedDeviceWithoutFreshPairingIsBlockedAndOtherCentralsStayBlocked() {
        final PairingSession session = new PairingSession(null);
        session.beginFreshPairing();
        assertFalse(session.allowConnection(A, PairingSession.BOND_BONDED));
        assertTrue(session.allowConnection(B, PairingSession.BOND_NONE));
        assertFalse(session.allowConnection(C, PairingSession.BOND_NONE));
        assertFalse(session.onBondStateChanged(A, PairingSession.BOND_BONDED));
    }

    @Test public void laterReconnectionIsLimitedToTheAddressEnrolledByThisFlow() {
        final PairingSession session = new PairingSession(A);
        assertTrue(session.allowConnection(A.toLowerCase(), PairingSession.BOND_BONDED));
        assertFalse(session.allowConnection(B, PairingSession.BOND_BONDED));
        assertFalse(session.allowConnection(A, PairingSession.BOND_NONE));
    }

    @Test public void canceledPairingCanRestartWithoutSavingStaleAddress() {
        final PairingSession session = new PairingSession(null);
        session.beginFreshPairing();
        assertTrue(session.allowConnection(A, PairingSession.BOND_NONE));
        session.onBondStateChanged(A, PairingSession.BOND_BONDING);
        session.onBondStateChanged(A, PairingSession.BOND_NONE);
        assertFalse(session.hasEnrolledDevice());
        assertTrue(session.isPairingArmed());
        assertTrue(session.allowConnection(B, PairingSession.BOND_NONE));
    }

    @Test public void timeoutAndDisconnectResetTheUnenrolledAttempt() {
        final PairingSession session = new PairingSession(null);
        session.beginFreshPairing();
        assertTrue(session.allowConnection(A, PairingSession.BOND_NONE));
        session.resetAttempt();
        assertFalse(session.hasEnrolledDevice());
        assertTrue(session.isPairingArmed());
        assertTrue(session.allowConnection(B, PairingSession.BOND_NONE));
        session.cancelFreshPairing();
        assertFalse(session.isPairingArmed());
        assertFalse(session.allowConnection(B, PairingSession.BOND_NONE));
    }

    @Test public void missingValidAndMalformedGattHandleSnapshotsAreHandledSafely() {
        assertFalse(PairingSession.handlesChanged(null, new int[]{12, 18}));
        assertFalse(PairingSession.handlesChanged("[12, 18]", new int[]{12, 18}));
        assertTrue(PairingSession.handlesChanged("[12, 19]", new int[]{12, 18}));
        assertTrue(PairingSession.handlesChanged("not handles", new int[]{12, 18}));
        assertTrue(PairingSession.handlesChanged("[12, x]", new int[]{12, 18}));
        assertTrue(PairingSession.handlesChanged("[12, 18]", null));
    }
}
