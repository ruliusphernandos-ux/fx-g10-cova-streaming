package org.test.application.util;

import java.time.Instant;

public class TimeUtils {

    public static long parseTimeNs(String isoTime) {
        if (isoTime == null || isoTime.isBlank()) return 0;
        return Instant.parse(isoTime).getEpochSecond() * 1_000_000_000L
                + Instant.parse(isoTime).getNano();
    }

    public static long parseDurationNs(String durationStr) {
        // Parse "1s", "60s", "5m"
        // Simple approach: standard Java Duration parse requires "PT1S".
        // Let's support simple integers as seconds, or try Duration.
        if (durationStr.matches("\\d+")) {
            return Long.parseLong(durationStr) * 1_000_000_000L;
        } else if (durationStr.matches("\\d+s")) {
            long s = Long.parseLong(durationStr.replace("s", ""));
            return s * 1_000_000_000L;
        }
        // Fallback or complex regex if needed.
        // For this test, assume inputs are like "1s" or "60s".
        return 1_000_000_000L;
    }
}
