package org.engine.api;

public record EngineConfig(
        long dtNanos,                         // 1 second = 1kkk nanoseconds
        double halfLifeAlpha,                 // Pre-calculated: 1 - exp(-ln2 * dt / HL)
        int windowSizeTicks,                  // For sliding window (e.g., 300 samples)
        long stalenessNanos
) {
    public EngineConfig {
        if (dtNanos <= 0) {
            throw new IllegalArgumentException("dt must be positive");
        }

        if (windowSizeTicks <= 0) {
            if (halfLifeAlpha <= 0 || halfLifeAlpha >= 1) {
                throw new IllegalArgumentException("Alpha must be (0,1) for EWM mode");
            }
        }
    }
}