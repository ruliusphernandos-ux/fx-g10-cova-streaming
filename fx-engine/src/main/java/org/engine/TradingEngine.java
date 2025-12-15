package org.engine;

import org.engine.api.EngineConfig;
import org.engine.api.TickConsumer;
import org.engine.math.CovarianceMatrix;
import org.engine.math.EwmEstimator;
import org.engine.math.SlidingWindowEstimator;
import org.engine.memory.OffHeapRingBuffer;
import org.engine.memory.SymbolMap;
import org.engine.telemetry.EngineTelemetry;
import org.engine.utils.PricingUtils;
import org.engine.utils.ReturnCalculator;


/**
 * The Core Covariance Engine.
 * <p>
 * Responsibilities:
 * 1. <b>Ingestion:</b> Receives ticks, validates them, and normalizes to USD.
 * 2. <b>Alignment:</b> Synchronizes asynchronous ticks onto a fixed time grid (e.g., every 1s).
 * 3. <b>Calculation:</b> Computes Log Returns and updates the Covariance Estimator.
 * 4. <b>Emission:</b> Publishes the matrix if data is fresh (not stale).
 * </p>
 */
public class TradingEngine implements TickConsumer, AutoCloseable {
    private static final Logger console = LoggerFactory.getLogger(TradingEngine.class);

    private final EngineConfig config;
    private final OffHeapRingBuffer ringBuffer;
    private final MarketState marketState;
    private final EngineTelemetry telemetry;
    private final JsonSerializer jsonSerializer;

    private final EwmEstimator ewmEstimator;                                    // Estimators (The Math Logic)
    private final SlidingWindowEstimator slidingEstimator;                      // Estimators (The Math Logic)
    private final boolean isEwm;                                                // Estimators (The Math Logic)

    private final double[] currentReturns = new double[SymbolMap.COUNT];        //Pre-allocated vector for returns to avoid GC

    private final double[] oldReturns = new double[SymbolMap.COUNT];            //Temporal buffer for reading history from RingBuffer

    private long nextEmitNs = Long.MIN_VALUE;                                   //The timestamp of the NEXT alignment boundary (e.g. 12:00:01.000)
    private boolean isInitialized = false;

    private long tickCount = 0;
    private long matrixCount = 0;
    private long invalidPriceDrops = 0;
    private long nonMonotonicDrops = 0;


    public TradingEngine(EngineConfig config) {
        this.config = config;
        this.marketState = new MarketState();
        this.telemetry = new EngineTelemetry();
        this.jsonSerializer = new JsonSerializer();

        //sets up buffer capacity (next power of 2)
        int cap = 1;
        int req = (config.windowSizeTicks() <= 0) ? 2 : config.windowSizeTicks() + 2;
        while (cap < req) cap *= 2;
        this.ringBuffer = new OffHeapRingBuffer(cap);

        this.isEwm = (config.windowSizeTicks() <= 0);
        this.ewmEstimator = new EwmEstimator(config.halfLifeAlpha());
        this.slidingEstimator = new SlidingWindowEstimator(config.windowSizeTicks());

    }

    @Override
    public void accept(long tsNs, int symbolId, double bid, double ask) {
        if (!isValidTick(tsNs, symbolId, bid, ask)) {
            return;
        }

        tickCount++;

        if (!isInitialized) {
            initializeTimeGrid(tsNs);
        }

        double mid = PricingUtils.calculateMid(bid, ask);
        double normalized = PricingUtils.normalizeToUsd(symbolId, mid);
        marketState.update(symbolId, normalized, tsNs);

        while (tsNs >= nextEmitNs) {
            long startCalc = System.nanoTime();
            processTimeBoundary(nextEmitNs);

            telemetry.recordCalculationLatency(System.nanoTime() - startCalc);

            nextEmitNs += config.dtNanos();
        }

        telemetry.checkAndReport(matrixCount, false);
    }

    /**
     * Checks requirements: "Drop non-monotonic" and "Guard against NaNs".
     */
    private boolean isValidTick(long tsNs, int symbolId, double bid, double ask) {
        if (Double.isNaN(bid) || Double.isNaN(ask) || bid <= 0 || ask <= 0) {
            invalidPriceDrops++;
            return false;
        }
        if (marketState.isNonMonotonic(symbolId, tsNs)) {
            nonMonotonicDrops++;
            return false;
        }
        return true;
    }

    /**
     * Formula: (current / dt) * dt returns the "floor" boundary.
     * Adding dt gives the "ceiling" (next boundary).
     * */
    private void initializeTimeGrid(long tsNs) {
        long dt = config.dtNanos();
        nextEmitNs = (tsNs / dt) * dt + dt;
        isInitialized = true;
    }

    /**
     * Executes the periodic calculation (e.g., every 1 second).
     * 1. Calculates Returns.
     * 2. Updates Covariance Matrix.
     * 3. Emits JSON (if not stale).
     */
    private void processTimeBoundary(long alignmentTs) {
        boolean hasValidCalc = false;

        // --- Step 1: Calculate Log Returns ---
        for (int i = 0; i < SymbolMap.COUNT; i++) {
            //Get P_t and P_{t-1} from State
            double[] prices = marketState.getPricesForReturn(i);
            double pNow = prices[0];
            double pOld = prices[1];

            // r = ln(P_t) - ln(P_{t-1})
            double ret = ReturnCalculator.computeLogReturn(pNow, pOld);
            currentReturns[i] = ret;

            //If we have valid numbers, we flag that calculation occurred
            if (ret != 0.0 || (!Double.isNaN(pNow) && !Double.isNaN(pOld))) {
                hasValidCalc = true;
            }
        }

        //Move state forward: P_t becomes P_{t-1} for the next cycle
        marketState.latchPrices();

        if (!hasValidCalc) return; // Still warming up

        // --- Step 2: Update Estimators ---
        updateEstimators(alignmentTs);
        matrixCount++;

        // --- Step 3: Output ---
        // Only emit if data is fresh (Staleness Filter)
        if (!marketState.isStale(alignmentTs, config.stalenessNanos())) {
            CovarianceMatrix mat = isEwm ? ewmEstimator.getMatrix() : slidingEstimator.getMatrix();
            String json = jsonSerializer.format(alignmentTs, mat);
            console.data(json);
        }
    }

    private void updateEstimators(long ts) {
        //Write to RingBuffer (history)
        long seq = ringBuffer.nextSlot();
        ringBuffer.writeTimestamp(seq, ts);
        for (int i = 0; i < SymbolMap.COUNT; i++) {
            ringBuffer.writeReturn(seq, i, currentReturns[i]);
        }

        if (isEwm) {
            ewmEstimator.update(currentReturns);
        } else {
            //Sliding window: read old returns that are falling out of window
            double[] leavingReturns = null;
            long windowSize = config.windowSizeTicks();

            if (seq >= windowSize) {
                long tailSeq = seq - windowSize;
                for (int i = 0; i < SymbolMap.COUNT; i++) {
                    oldReturns[i] = ringBuffer.readReturn(tailSeq, i);
                }
                leavingReturns = oldReturns;
            }
            slidingEstimator.update(currentReturns, leavingReturns);
        }
    }


    /** Relying on the JVM Garbage Collector to free the memory */
    @Override
    public void close() {
        telemetry.checkAndReport(matrixCount, true);

        System.err.printf("""
                Engine Stopped. Stats:\s
                - Ticks Processed: %s
                - Matrices Emitted: %s
                - Drops (Non-Monotonic): %s
                - Drops (Invalid Price): %s
                \s""",
                tickCount, matrixCount, nonMonotonicDrops, invalidPriceDrops);
    }

}