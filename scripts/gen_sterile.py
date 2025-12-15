import numpy as np
import data_common

# CONFIG FOR MATH VALIDATION
# --------------------------
# 1. Betas = 1.0: All pairs move EXACTLY together.
# 2. Noise = 0.0: No random deviations per pair.
# 3. Step = 1ms:  Fast, tight sampling to reduce alignment errors.

betas = np.array([1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0])

data_common.generate_ticks(
    filename="../data/integration_test_sterile.csv",
    lines=500_000,          # Enough for a good plot
    step_ns=1_000_000,      # 1ms (Low Asynchrony = Better for Math Check)
    betas=betas,
    market_vol=0.0001,      # Normal volatility
    noise_vol=0.0           # ZERO noise (Sterile)
)