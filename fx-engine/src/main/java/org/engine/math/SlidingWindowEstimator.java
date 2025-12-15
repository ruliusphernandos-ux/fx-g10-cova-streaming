package org.engine.math;

import org.engine.memory.SymbolMap;

/**
 * Sliding Window Covariance Estimator.
 * Complexity: O(1) per update (independent of window size).
 *
 * Formula:
 * Cov(X, Y) = E[XY] - E[X]E[Y]
 * Cov(X, Y) = (SumXY / N) - (SumX / N) * (SumY / N)
 */
public class SlidingWindowEstimator {

    private final int windowSize;
    private final int dim = SymbolMap.COUNT;

    // State: Running Sums
    private final double[] sums = new double[dim];

    // State: Running Cross Products (Flattened 9x9)
    // Sum(x_i * x_j)
    private final double[] crossSums = new double[dim * dim];

    // Output container
    private final CovarianceMatrix covariance = new CovarianceMatrix();

    // Current sample count (warmup handling)
    private int count = 0;

    public SlidingWindowEstimator(int windowSize) {
        this.windowSize = windowSize;
    }

    /**
     * Updates the running sums.
     * @param add The vector entering the window (r_t)
     * @param remove The vector leaving the window (r_{t-N}), or null if warming up.
     */
    public void update(double[] add, double[] remove) {
        // 1. Update Sums & CrossSums
        for (int i = 0; i < dim; i++) {
            double add_i = add[i];
            double remove_i = (remove != null) ? remove[i] : 0.0;

            // Update Sum X
            sums[i] += add_i - remove_i;

            // Update Sum XY (Row i)
            for (int j = 0; j < dim; j++) {
                double add_j = add[j];
                double remove_j = (remove != null) ? remove[j] : 0.0;

                int idx = i * dim + j;

                // Add new cross-product, subtract old cross-product
                crossSums[idx] += (add_i * add_j) - (remove_i * remove_j);
            }
        }

        // 2. Update Count
        if (remove == null) {
            count++;
        }
        // else count remains constant (windowSize)
    }

    public CovarianceMatrix getMatrix() {
        double N = (double) count;
        if (N < 2) return covariance; // Avoid division by zero/garbage

        double[] matData = covariance.backingArray();

        // Compute Covariance from Sums
        // Cov(i,j) = (SumXY / N) - (SumX / N)*(SumY / N)
        // Optimization: (SumXY - (SumX*SumY)/N) / N

        for (int i = 0; i < dim; i++) {
            for (int j = 0; j < dim; j++) {
                int idx = i * dim + j;

                double s_ij = crossSums[idx];
                double s_i = sums[i];
                double s_j = sums[j];

                // Population Covariance formula (as per requirement B)
                double cov = (s_ij / N) - ((s_i / N) * (s_j / N));

                matData[idx] = cov;
            }
        }

        return covariance;
    }
}
