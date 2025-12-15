package org.engine;

import org.engine.memory.SymbolMap;

import java.util.Arrays;

/**
 * Manages the "Last observation carried forward" (LOCF) state for all symbols.
 * <p>
 * This class is responsible for:
 * 1. Storing the latest normalized price for each symbol.
 * 2. Tracking the timestamp of the last update (for staleness checks).
 * 3. Maintaining the "Aligned Price" (Price at t-1) for return calculations.
 * </p>
 */
public class MarketState {

    // P_t: The most recent valid price received from the feed
    private final double[] latestPrices = new double[SymbolMap.COUNT];

    // P_{t-1}: The price latched at the previous alignment boundary
    private final double[] alignedPrices = new double[SymbolMap.COUNT];

    // Timestamp of the last valid tick per symbol (for staleness)
    private final long[] lastUpdateTs = new long[SymbolMap.COUNT];

    public MarketState() {
        // Initialize to NaN so we can distinguish "No Data" from "Zero Price"
        Arrays.fill(latestPrices, Double.NaN);
        Arrays.fill(alignedPrices, Double.NaN);
        Arrays.fill(lastUpdateTs, 0);
    }

    /**
     * Updates the LOCF state for a specific symbol.
     * @param symbolId The symbol index (0-8).
     * @param price The normalized USD price.
     * @param tsNs The timestamp of occurrence.
     */
    public void update(int symbolId, double price, long tsNs) {
        latestPrices[symbolId] = price;
        lastUpdateTs[symbolId] = tsNs;
    }

    /**
     * Checks if the incoming timestamp is older than the last seen timestamp.
     * Used to enforce monotonicity.
     */
    public boolean isNonMonotonic(int symbolId, long tsNs) {
        return tsNs < lastUpdateTs[symbolId];
    }

    /**
     * Checks if any symbol has not received an update within the threshold.
     */
    public boolean isStale(long currentTs, long thresholdNs) {
        for (long lastTs : lastUpdateTs) {
            // If never seen (0) or gap > threshold
            if (lastTs == 0 || (currentTs - lastTs) > thresholdNs) {
                return true;
            }
        }
        return false;
    }

    /**
     * Retrieves current (P_t) and previous (P_{t-1}) prices for a symbol.
     * @param symbolId The symbol index.
     * @return array [P_t, P_{t-1}]
     */
    public double[] getPricesForReturn(int symbolId) {
        return new double[] { latestPrices[symbolId], alignedPrices[symbolId] };
    }

    /**
     * "Latches" the state. The current price becomes the previous price
     * for the next calculation cycle.
     */
    public void latchPrices() {
        System.arraycopy(latestPrices, 0, alignedPrices, 0, SymbolMap.COUNT);
    }
}
