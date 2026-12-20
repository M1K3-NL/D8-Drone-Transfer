package nl.district8.dronetransfer;

final class CfrTimeline {
    static final long INTERVAL_US = 40_000L;
    static final long DROP = -1L;
    private final long frameCount;
    private long firstTimeUs;
    private long nextFrame;
    private boolean started;

    CfrTimeline(long durationUs) {
        frameCount = frameCount(durationUs);
    }

    static long frameCount(long durationUs) {
        if (durationUs <= 0) throw new IllegalArgumentException("Ongeldige videoduur");
        return Math.max(1L, Math.round(durationUs / (double) INTERVAL_US));
    }

    long select(long inputTimeUs) {
        if (!started) {
            firstTimeUs = inputTimeUs;
            started = true;
        }
        long relativeUs = inputTimeUs - firstTimeUs;
        long slot = Math.floorDiv(relativeUs + (INTERVAL_US - 1) / 2, INTERVAL_US);
        if (slot < nextFrame || slot >= frameCount) return DROP;
        if (slot != nextFrame) throw new IllegalStateException("Bronvideo mist beeld voor CFR-frame " + nextFrame);
        return firstTimeUs + nextFrame++ * INTERVAL_US;
    }

    void reset() {
        started = false;
        nextFrame = 0;
    }
}
