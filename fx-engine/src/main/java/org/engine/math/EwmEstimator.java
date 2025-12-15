package org.engine.math;

import org.engine.memory.SymbolMap;

public class EwmEstimator {

    private final double alpha;
    private final double oneMinusAlpha;

    private final double[] mean = new double[SymbolMap.COUNT];
    private final CovarianceMatrix covariance = new CovarianceMatrix();

    // Pre-allocated temps
    private final double[] delta = new double[SymbolMap.COUNT]; // x - mu_old
    private final double[] diff = new double[SymbolMap.COUNT];  // x - mu_new

    private boolean isInitialized = false;

    public EwmEstimator(double alpha) {
        this.alpha = alpha;
        this.oneMinusAlpha = 1.0 - alpha;
    }

    public void update(double[] returns) {
        int dim = SymbolMap.COUNT;

        if (!isInitialized) {
            System.arraycopy(returns, 0, mean, 0, dim);
            isInitialized = true;
            return;
        }

        // 1. Calculate Delta and New Mean
        for (int i = 0; i < dim; i++) {
            double x = returns[i];
            double mu_old = mean[i];

            delta[i] = x - mu_old;
            double mu_new = mu_old + (alpha * delta[i]);

            mean[i] = mu_new;
            diff[i] = x - mu_new;
        }

        // 2. Update Covariance Matrix (Flattened)
        double[] C = covariance.backingArray();

        for (int i = 0; i < dim; i++) {
            for (int j = 0; j < dim; j++) { // We compute full matrix (not just upper triangular) for simplicity
                int idx = i * dim + j;
                double old_sigma = C[idx];

                // Formula: (1-a)*Sigma + a * (delta_i * diff_j)
                double update = alpha * delta[i] * diff[j];
                C[idx] = (oneMinusAlpha * old_sigma) + update;
            }
        }
    }

    public CovarianceMatrix getMatrix() {
        return covariance;
    }
}
