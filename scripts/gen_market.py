import numpy as np
import data_common

# CONFIG FOR EPPS EFFECT
# ----------------------
# 1. Betas = Mixed: Some positive, some negative (Like real USD strength).
# 2. Noise = High:  Pairs do their own thing sometimes.
# 3. Step = 100ms:  HUGE gaps between ticks. This forces the Epps Effect.

# Real-ish correlations (EUR vs JPY vs CAD...)
betas = np.array([1.0, -0.8, 0.9, 0.8, 0.8, -0.7, -0.8, -0.5, -0.5])

data_common.generate_ticks(
    filename="../data/integration_test_market.csv",
    lines=1_200_000,        # 1 Hour of data (needed for 300s window)
    step_ns=100_000_000,    # 100ms (High Asynchrony)
    betas=betas,
    market_vol=0.0001,
    noise_vol=0.00005       # Significant noise
)