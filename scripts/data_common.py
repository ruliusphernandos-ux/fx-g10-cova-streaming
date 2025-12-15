import numpy as np

# Standard G10 Pairs matching your Java SymbolMap
SYMBOLS = ["EURUSD", "USDJPY", "GBPUSD", "AUDUSD", "NZDUSD", "USDCAD", "USDCHF", "USDNOK", "USDSEK"]
START_TIME = 1730000000000000000

def generate_ticks(filename, lines, step_ns, betas, market_vol, noise_vol):
    """
    Generates CSV data based on Geometric Brownian Motion.

    :param filename: Output path
    :param lines: Number of ticks to generate
    :param step_ns: Time gap between ticks (controls asynchrony)
    :param betas: Array of sensitivity to market factor (Correlation driver)
    :param market_vol: Volatility of the common market factor
    :param noise_vol: Volatility of the specific pair (Idiosyncratic noise)
    """
    print(f"Generating {lines} ticks to {filename}...")
    print(f"  > Step: {step_ns} ns")
    print(f"  > Market Vol: {market_vol}")
    print(f"  > Noise Vol:  {noise_vol}")

    # Initial prices (Roughly realistic G10 levels)
    prices = np.array([1.0500, 150.00, 1.2000, 0.6500, 0.6000, 1.3500, 0.9000, 10.50, 10.40])

    with open(filename, "w") as f:
        f.write("ts_ns,symbol,bid,ask\n")
        ts = START_TIME

        for i in range(lines):
            # 1. Market Shock (Common to all)
            market_shock = np.random.normal(0, market_vol)

            # 2. Idiosyncratic Shock (Specific to one pair)
            idiosyncratic_shocks = np.random.normal(0, noise_vol, 9)

            # 3. Calculate Returns: Beta * Market + Noise
            total_returns = (betas * market_shock) + idiosyncratic_shocks

            # 4. Update Prices
            prices *= (1 + total_returns)

            # 5. Emit ONE tick (Asynchronous sampling)
            sym_idx = i % 9
            p = prices[sym_idx]
            sym = SYMBOLS[sym_idx]

            # Write 1bp spread
            f.write(f"{ts},{sym},{p:.5f},{p*1.0001:.5f}\n")
            ts += step_ns

    print("Done.")