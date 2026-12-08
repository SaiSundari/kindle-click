package jp.kshoji.blehid;

/** One-way lifecycle gate shared by delayed and queued peripheral work. */
final class PeripheralTaskGate {
    private volatile boolean stopped;

    boolean isStopped() { return stopped; }

    boolean isRunning() { return !stopped; }

    synchronized boolean stop() {
        if (stopped) return false;
        stopped = true;
        return true;
    }
}
