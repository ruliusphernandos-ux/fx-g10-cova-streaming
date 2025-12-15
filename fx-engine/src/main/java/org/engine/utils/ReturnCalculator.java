package org.engine.utils;

public final class ReturnCalculator {

    private ReturnCalculator() {}

    /**
     * Computes Log Return: ln(current) - ln(previous).
     * Handles NaNs/Zeros safely (returns 0.0 if invalid).
     */
    public static double computeLogReturn(double pNow, double pOld) {
        // Fast NaN check
        if (Double.isNaN(pNow) || Double.isNaN(pOld) || pNow <= 0 || pOld <= 0) {
            return 0.0;
        }
        // Intrinsic: Math.log is usually mapped to CPU instructions
        return Math.log(pNow) - Math.log(pOld);
    }
}