package org.engine.utils;

import org.engine.memory.SymbolMap;

/**
 * Utilities for normalizing FX prices into a common "USD Numeraire".
 *
 * <p>Why this is necessary:
 * To calculate a valid covariance matrix, all assets must be denominated in the same currency (USD).
 * <br> - For "X/USD" pairs (e.g. EURUSD), the price is already in USD.
 * <br> - For "USD/X" pairs (e.g. USDJPY), the price is in Yen/Francs. We must invert it (1/P)
 *   to represent the value of the foreign unit in USD.
 * </p>
 */
public final class PricingUtils {

    // Private constructor to prevent instantiation
    private PricingUtils() {}

    /**
     * Calculates mid-price.
     * Inlined by JIT. Cost: 0.
     * Using the Mid-Price (instead of just Bid or just Ask) acts as a filter for Bid-Ask bounce.
     * If used only "Bid", the price would "bounce" down every time someone sold,
     * creating fake volatility. Averaging them smooths this out.
     */
    public static double calculateMid(double bid, double ask) {
        return (bid + ask) * 0.5;
    }
    /**
     * Normalizes the price to USD terms.
     * @param symbolId The internal ID of the pair.
     * @param price The raw mid-price.
     * @return P for Quote-USD, or 1/P for Base-USD.
     */
    public static double normalizeToUsd(int symbolId, double price) {
        if (SymbolMap.isUsdBase(symbolId)) {
            return 1.0 / price;
        }
        return price;
    }
}
