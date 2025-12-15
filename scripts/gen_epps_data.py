import time
import numpy as np
import os

# CONFIGURATION
# -----------------------------
filename = "../data/epps_test.csv"
lines = 1_200_000  # 1.2 Million ticks (~33 hours of simulated time at 100ms)

# EPPS reproduction principles :
# 1. High Asynchrony: 100ms between ticks.
#    At 1s sampling, this lag destroys correlation.
step_ns = 100_000_000

# 2. Perfect Correlation: All Betas = 1.0.
#    This ensures the "True" correlation is 1.0, so the drop at 1s is obvious.
betas = np.array([1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0])

# Initial Prices (G10)
prices = np.array([1.0500, 150.00, 1.2000, 0.6500, 0.6000, 1.3500, 0.9000, 10.50, 10.40])
symbols = ["EURUSD", "USDJPY", "GBPUSD", "AUDUSD", "NZDUSD", "USDCAD", "USDCHF", "USDNOK", "USDSEK"]

# -----------------------------

print(f"Generating {lines} ticks to {filename}...")
print(f"Time Step: {step_ns} ns (High Asynchrony)")

start = time.time()
sim_time = 1730000000000000000

with open(filename, "w") as f:
    f.write("ts_ns,symbol,bid,ask\n")

    # We buffer writes for speed (like your benchmark script)
    buffer = []
    BUFFER_SIZE = 10000

    for i in range(lines):
        # 1. Generate Returns (Math)
        # Market moves random amount
        market_shock = np.random.normal(0, 0.0001)
        # Assets follow market (Beta=1.0) + tiny noise
        idiosyncratic_shocks = np.random.normal(0, 0.00001, 9)

        total_returns = (betas * market_shock) + idiosyncratic_shocks

        # 2. Update Prices
        prices *= (1 + total_returns)

        # 3. Pick ONE symbol to tick (Asynchronous!)
        sym_idx = i % 9
        p = prices[sym_idx]
        sym = symbols[sym_idx]

        # 4. Add to buffer
        # Spread = 1 pip (approx)
        row = f"{sim_time},{sym},{p:.5f},{p*1.0001:.5f}\n"
        buffer.append(row)

        sim_time += step_ns

        if len(buffer) >= BUFFER_SIZE:
            f.writelines(buffer)
            buffer = []

    # Write remaining
    if buffer:
        f.writelines(buffer)

print(f"Done in {time.time() - start:.2f}s")