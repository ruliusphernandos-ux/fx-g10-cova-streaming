package org.engine.telemetry;

import org.engine.Logger;
import org.engine.LoggerFactory;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.util.List;

public class EngineTelemetry {

    private static final Logger LOG = LoggerFactory.getLogger(EngineTelemetry.class);
    private static final long REPORT_INTERVAL_NS = 30_000_000_000L; // 30s

    private final LatencyTracker tracker = new LatencyTracker();
    private long lastReportTime = System.nanoTime();

    public void recordCalculationLatency(long durationNs) {
        tracker.record(durationNs);
    }

    public void checkAndReport(long matrixCount, boolean force) {
        long now = System.nanoTime();
        if (force || (now - lastReportTime > REPORT_INTERVAL_NS)) {
            printMetrics(matrixCount);
            lastReportTime = now;
        }
    }

    private void printMetrics(long matrixCount) {
        long[] stats = tracker.getPercentiles();
        long p50 = stats[0];
        long p95 = stats[1];
        long p99 = stats[2];

        // 1. Print Latency (Yellow/Progress style to stay compatible with CLI bars)
        // Starts with \n to clear current line
        LOG.progress("\n>>> [METRICS] Matrices: %d | Latency(us): p50=%d, p95=%d, p99=%d",
                matrixCount, p50 / 1000, p95 / 1000, p99 / 1000);

        // 2. Print Memory
        printMemoryStats();

        // 3. Reset
        tracker.reset();
    }

    private void printMemoryStats() {
        MemoryMXBean heap = ManagementFactory.getMemoryMXBean();
        long heapUsed = heap.getHeapMemoryUsage().getUsed();
        double heapMB = heapUsed / (1024.0 * 1024.0);

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(">>> [RAM] Heap: %.2f MB", heapMB));

        List<BufferPoolMXBean> pools = ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class);
        for (BufferPoolMXBean pool : pools) {
            double poolMB = pool.getMemoryUsed() / (1024.0 * 1024.0);
            sb.append(String.format(" | %s: %.2f MB", pool.getName(), poolMB));
        }

        LOG.progress(sb.toString()); // Print as progress/info
        System.err.println(); // Force new line
    }
}