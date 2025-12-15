package org.engine.math;

import org.engine.memory.SymbolMap;

import java.util.Arrays;

/**
 * Represents a 9x9 Covariance Matrix flattened into a single double[] array.
 * Size = 81 doubles.
 * Access: index = row * 9 + col
 */
public class CovarianceMatrix {

    public static final int DIM = SymbolMap.COUNT; // 9
    private final double[] data;

    public CovarianceMatrix() {
        this.data = new double[DIM * DIM];
    }

    public double get(int row, int col) {
        return data[row * DIM + col];
    }

    public void set(int row, int col, double val) {
        data[row * DIM + col] = val;
    }

    // Fast access for the EWM Estimator
    public double[] backingArray() {
        return data;
    }

    public void clear() {
        Arrays.fill(data, 0.0);
    }

    // Copy content from another matrix (for buffering)
    public void copyFrom(CovarianceMatrix other) {
        System.arraycopy(other.data, 0, this.data, 0, this.data.length);
    }
}
