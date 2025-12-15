package org.engine.telemetry;

import java.util.Arrays;

/**
 * A Zero-GC latency recorder backed by a pre-allocated primitive array.
 */
public class LatencyTracker {
    // 16k samples buffer. If we process faster than this per reporting interval,
    // we just drop the extra samples (statistical sampling).
    private final long[] buffer = new long[16384];
    private int count = 0;

    public void record(long ns) {
        if (count < buffer.length) {
            buffer[count++] = ns;
        }
    }

    /**
     * Returns array [p50, p95, p99] in nanoseconds.
     * WARNING: Sorts the internal buffer in-place.
     */
    public long[] getPercentiles() {
        if (count == 0) return new long[]{0, 0, 0};

        // Dual-Pivot Quicksort (Primitives) -> Zero Allocation
        Arrays.sort(buffer, 0, count);

        long p50 = buffer[(int) (count * 0.50)];
        long p95 = buffer[(int) (count * 0.95)];
        long p99 = buffer[(int) (count * 0.99)];

        return new long[]{p50, p95, p99};
    }

    public void reset() {
        count = 0;
    }
}