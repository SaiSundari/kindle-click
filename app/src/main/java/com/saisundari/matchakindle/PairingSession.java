package com.saisundari.matchakindle;

/** In-memory policy for explicitly enrolling a newly bonded Kindle Central. */
final class PairingSession {
    static final String PREFERENCES_NAME = "sais_matcha_kindle_private";
    static final String KEY_APPROVED_ADDRESS = "pairing.approvedCentralAddress";
    static final String KEY_GATT_HANDLES = "pairing.lastGattHandles";
    static final String KEY_PHONE_BATTERY = "battery.reportPhone";
    static final String KEY_BATTERY_LEVEL = "battery.fixedLevel";
    static final int BOND_NONE = 10;
    static final int BOND_BONDING = 11;
    static final int BOND_BONDED = 12;

    private String enrolledAddress;
    private String candidateAddress;
    private boolean pairingArmed;
    private boolean sawBonding;
    private boolean bondComplete;
    private boolean subscribed;

    PairingSession(final String enrolledAddress) {
        this.enrolledAddress = isValidAddress(enrolledAddress) ? enrolledAddress : null;
    }

    static boolean isValidAddress(final String address) {
        return address != null && address.matches("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}");
    }

    private static boolean sameAddress(final String left, final String right) {
        return left != null && right != null && left.equalsIgnoreCase(right);
    }

    synchronized void beginFreshPairing() {
        enrolledAddress = null;
        candidateAddress = null;
        pairingArmed = true;
        sawBonding = false;
        bondComplete = false;
        subscribed = false;
    }

    synchronized boolean hasEnrolledDevice() { return enrolledAddress != null; }
    synchronized String enrolledAddress() { return enrolledAddress; }
    synchronized boolean isEnrolledAddress(final String address) {
        return sameAddress(enrolledAddress, address);
    }
    synchronized boolean isPairingArmed() { return pairingArmed; }
    synchronized boolean isPairingCandidate(final String address) {
        return pairingArmed && sameAddress(candidateAddress, address);
    }
    synchronized boolean hasObservedBonding(final String address) {
        return pairingArmed && sawBonding && sameAddress(candidateAddress, address);
    }

    synchronized void resetAttempt() {
        candidateAddress = null;
        sawBonding = false;
        bondComplete = false;
        subscribed = false;
    }

    synchronized void cancelFreshPairing() {
        resetAttempt();
        pairingArmed = false;
    }

    static boolean handlesChanged(final String saved, final int[] current) {
        if (saved == null) return false;
        if (current == null || current.length != 2 || current[0] < 0 || current[1] < 0) return true;
        if (!saved.matches("\\[\\d+, \\d+\\]")) return true;
        try {
            final String[] values = saved.substring(1, saved.length() - 1).split(", ");
            final int first = Integer.parseInt(values[0]);
            final int second = Integer.parseInt(values[1]);
            return first < 0 || second < 0 || first != current[0] || second != current[1];
        } catch (final NumberFormatException malformed) {
            return true;
        }
    }

    synchronized boolean allowConnection(final String address, final int bondState) {
        if (!isValidAddress(address)) return false;
        if (!pairingArmed) {
            return sameAddress(enrolledAddress, address) && bondState == BOND_BONDED;
        }
        if (candidateAddress == null) {
            // A device already bonded before the user started setup is not a fresh pairing.
            if (bondState == BOND_BONDED) return false;
            candidateAddress = address;
        }
        if (!sameAddress(candidateAddress, address)) return false;
        if (bondState == BOND_BONDING) sawBonding = true;
        return bondState != BOND_BONDED || (sawBonding && bondComplete);
    }

    /** Returns true when this event completes enrollment and the caller should persist the address. */
    synchronized boolean onBondStateChanged(final String address, final int bondState) {
        if (!pairingArmed || !isValidAddress(address)) return false;
        if (candidateAddress == null && bondState == BOND_BONDING) candidateAddress = address;
        if (!sameAddress(address, candidateAddress)) return false;
        if (bondState == BOND_BONDING) sawBonding = true;
        if (bondState == BOND_NONE) {
            resetAttempt();
            return false;
        }
        if (bondState == BOND_BONDED && sawBonding) bondComplete = true;
        return finishEnrollmentIfReady();
    }

    /** Returns true when this subscription completes enrollment and the caller should persist the address. */
    synchronized boolean onInputSubscribed(final String address) {
        if (!pairingArmed || !isValidAddress(address) || !sameAddress(address, candidateAddress)) return false;
        subscribed = true;
        return finishEnrollmentIfReady();
    }

    private boolean finishEnrollmentIfReady() {
        if (!pairingArmed || !sawBonding || !bondComplete || !subscribed || candidateAddress == null) return false;
        enrolledAddress = candidateAddress;
        candidateAddress = null;
        pairingArmed = false;
        return true;
    }
}
