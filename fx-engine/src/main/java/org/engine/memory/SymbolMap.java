package org.engine.memory;

/**
 * Static mapping of G10 pairs to integer IDs (0..8).
 * This allows us to use fast array indexing (double[9]) instead of Map lookups.
 */
public final class SymbolMap {
    public static final int EURUSD = 0;
    public static final int USDJPY = 1;
    public static final int GBPUSD = 2;
    public static final int AUDUSD = 3;
    public static final int NZDUSD = 4;
    public static final int USDCAD = 5;
    public static final int USDCHF = 6;
    public static final int USDNOK = 7;
    public static final int USDSEK = 8;

    public static final int COUNT = 9;

    private static final String[] NAMES = {
            "EURUSD", "USDJPY", "GBPUSD", "AUDUSD", "NZDUSD", "USDCAD", "USDCHF", "USDNOK", "USDSEK"
    };

    /**
     * String-to-int mapping.
     * Since the inputs are valid G10 pairs, need to optimize.
     */
    public static int fromString(String symbol) {
        return switch (symbol) {
            case "EURUSD" -> EURUSD;
            case "USDJPY" -> USDJPY;
            case "GBPUSD" -> GBPUSD;
            case "AUDUSD" -> AUDUSD;
            case "NZDUSD" -> NZDUSD;
            case "USDCAD" -> USDCAD;
            case "USDCHF" -> USDCHF;
            case "USDNOK" -> USDNOK;
            case "USDSEK" -> USDSEK;
            default -> throw new IllegalArgumentException("Unknown G10 pair: " + symbol);
        };
    }

    public static String toString(int id) {
        if (id < 0 || id >= COUNT) return "UNKNOWN";
        return NAMES[id];
    }

    /** Checks on whether the USD is a base currency (USDxxx) or Quote (xxxUSD) */
    public static boolean isUsdBase(int id) {
        // EURUSD (0), GBPUSD (2), AUDUSD (3), NZDUSD (4) -> USD is Quote (P)
        // USDJPY (1), USDCAD (5), USDCHF (6), USDNOK (7), USDSEK (8) -> USD is Base (1/P)
        return switch (id) {
            case USDJPY, USDCAD, USDCHF, USDNOK, USDSEK -> true;
            default -> false;
        };
    }
}
