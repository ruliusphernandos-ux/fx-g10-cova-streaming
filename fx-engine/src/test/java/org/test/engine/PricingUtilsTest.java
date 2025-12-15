package org.test.engine;

import org.engine.memory.SymbolMap;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.engine.utils.PricingUtils;
class PricingUtilsTest {

    private static final double DELTA = 1e-9; //Floating point tolerance

    @Test
    void testNormalize_QuoteUsd_ReturnsSamePrice() {
        // EURUSD (Symbol 0) is a "Quote USD" pair (X/USD).
        // The price is already in USD.
        // Expected: 1.05 -> 1.05

        int symbolId = SymbolMap.EURUSD;
        double rawPrice = 1.0500;

        double normalized = PricingUtils.normalizeToUsd(symbolId, rawPrice);

        Assertions.assertEquals(1.0500, normalized, DELTA,
                "EURUSD should not be inverted");
    }

    @Test
    void testNormalize_UsdBase_ReturnsInvertedPrice() {
        // USDJPY (Symbol 1) is a "Base USD" pair (USD/X).
        // The price is in JPY. We need 1/P to get USD value.
        // Expected: 150.00 -> 0.00666...

        int symbolId = SymbolMap.USDJPY;
        double rawPrice = 150.00;

        double normalized = PricingUtils.normalizeToUsd(symbolId, rawPrice);
        double expected = 1.0 / 150.00;

        Assertions.assertEquals(expected, normalized, DELTA,
                "USDJPY should be inverted (1/P)");
    }

    @Test
    void testCalculateMid() {
        double bid = 1.0500;
        double ask = 1.0502;

        double mid = PricingUtils.calculateMid(bid, ask);

        Assertions.assertEquals(1.0501, mid, DELTA,
                "Mid price should be average of bid and ask");
    }
}