import argparse
import pandas as pd
import numpy as np
import json
import matplotlib.pyplot as plt
import sys
import os

# --- CONFIG ---
DT_SECONDS = 1.0
HALFLIFE_SECONDS = 60.0
SYM_A = "EURUSD"
SYM_B = "USDJPY"

def log(msg):
    print(f"[Validation] {msg}")

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--csv", required=True)
    parser.add_argument("--json", required=True)
    args = parser.parse_args()

    # 1. Load Engine Output
    log(f"Reading Engine Output: {args.json}...")
    engine_data = []

    with open(args.json, "r") as f:
        for line in f:
            if line.strip().startswith("{"):
                try:
                    data = json.loads(line)
                    ts = pd.to_datetime(data["ts"], unit="ns")
                    matrix = np.array(data["matrix"])
                    # Assuming standard ID mapping: 0=EURUSD, 1=USDJPY
                    # If your map is different, update these indices!
                    val = matrix[0, 1]
                    engine_data.append({"ts": ts, "java_val": val})
                except:
                    pass

    if not engine_data:
        log("Error: No valid JSON data.")
        sys.exit(1)

    df_java = pd.DataFrame(engine_data).set_index("ts").sort_index()
    start_time = df_java.index.min()
    end_time = df_java.index.max()

    log(f"Engine Time Range: {start_time} <--> {end_time}")

    # 2. Load Ground Truth (Optimized Scan)
    log(f"Loading CSV Data...")
    chunks = []
    query_start = start_time - pd.Timedelta(seconds=60)
    query_end = end_time + pd.Timedelta(seconds=10)

    for chunk in pd.read_csv(args.csv, names=["ts_ns", "symbol", "bid", "ask"], header=0, chunksize=500_000, engine='c'):
        q_start = query_start.value
        q_end = query_end.value
        c_min = chunk["ts_ns"].min()
        c_max = chunk["ts_ns"].max()

        if c_max < q_start: continue
        if c_min > q_end: break

        mask = (chunk["ts_ns"] >= q_start) & (chunk["ts_ns"] <= q_end)
        if mask.any():
            chunks.append(chunk.loc[mask])

    if not chunks:
        log("Error: No matching CSV data found.")
        sys.exit(1)

    df_csv = pd.concat(chunks)
    df_csv["ts"] = pd.to_datetime(df_csv["ts_ns"], unit="ns")
    df_csv["mid"] = (df_csv["bid"] + df_csv["ask"]) / 2.0

    # 3. Resample & Normalize
    log("Resampling to 1s grid...")
    wide = df_csv.pivot_table(index="ts", columns="symbol", values="mid")
    wide = wide.ffill()

    # Use 'right' label to match Java's "End of Bucket" logic
    wide_1s = wide.resample("1s", label='right', closed='right').last().ffill()

    # Inversion Logic
    if SYM_B in wide_1s.columns and SYM_B.startswith("USD"):
        wide_1s[SYM_B] = 1.0 / wide_1s[SYM_B]

    log_returns = np.log(wide_1s).diff().fillna(0)

    # 4. Python Recursive Logic (Digital Twin)
    log("Running Python Recursive Estimator...")
    alpha = 1.0 - np.exp(-np.log(2) * DT_SECONDS / HALFLIFE_SECONDS)

    dim = 9
    mean = np.zeros(dim)
    cov = np.zeros((dim, dim))
    ref_vals = []
    ref_idx = []

    idx_A = log_returns.columns.get_loc(SYM_A)
    idx_B = log_returns.columns.get_loc(SYM_B)

    for t in range(len(log_returns)):
        x = log_returns.iloc[t].values
        if len(x) < dim: x = np.pad(x, (0, dim - len(x)))

        # Initialization logic
        if np.all(mean == 0):
             mean = x
             ref_vals.append(0.0)
             ref_idx.append(log_returns.index[t])
             continue

        delta = x - mean
        mean = mean + (alpha * delta)
        diff = x - mean

        update = alpha * np.outer(delta, diff)
        cov = ((1.0 - alpha) * cov) + update

        ref_vals.append(cov[idx_A, idx_B])
        ref_idx.append(log_returns.index[t])

    df_python = pd.DataFrame({"python_val": ref_vals}, index=ref_idx)

    # 5. Merge and Compare
    # Merge Java and Python on nearest timestamp (tolerance 1s)
    comparison = pd.merge_asof(df_java, df_python, left_index=True, right_index=True, direction='nearest', tolerance=pd.Timedelta("1s"))

    # Drop NaNs (where alignment failed)
    comparison = comparison.dropna()

    # Skip Warmup (First 50 points)
    if len(comparison) > 50:
        comparison = comparison.iloc[50:]

    java_mean = comparison["java_val"].mean()
    py_mean = comparison["python_val"].mean()

    # Calculate Correlation between the two engines
    corr = comparison["java_val"].corr(comparison["python_val"])

    print("-" * 40)
    print(f"Java Mean:   {java_mean:.4e}")
    print(f"Python Mean: {py_mean:.4e}")
    print(f"ERROR (%):   {abs(java_mean - py_mean)/abs(py_mean)*100:.2f}%")
    print(f"SHAPE CORR:  {corr:.4f} (Should be > 0.90)")
    print("-" * 40)

# 6. Advanced Plotting
    log("Generating Professional Plots...")

    # Setup a grid of plots
    fig, (ax1, ax2) = plt.subplots(2, 1, figsize=(12, 10))

    # --- Plot 1: Full History (Log Scale option usually helps, but let's stick to linear) ---
    ax1.plot(comparison.index, comparison["java_val"], label="Java Engine", alpha=0.7, linewidth=1.5, color='blue')
    ax1.plot(comparison.index, comparison["python_val"], label="Python Reference", alpha=0.7, linestyle="--", linewidth=1.5, color='orange')
    ax1.set_title(f"Full History: {SYM_A} vs {SYM_B} (Corr: {corr:.4f})")
    ax1.set_ylabel("Covariance")
    ax1.legend(loc='upper right')
    ax1.grid(True, alpha=0.3)

    # --- Plot 2: Zoomed View (The "Proof") ---
    # We take a slice from the middle where things are stable
    mid_point = len(comparison) // 2
    zoom_window = 200 # Show 200 seconds detail

    # Safety check if dataset is small
    if len(comparison) > zoom_window:
        start_idx = mid_point
        end_idx = mid_point + zoom_window
        zoom_df = comparison.iloc[start_idx : end_idx]

        ax2.plot(zoom_df.index, zoom_df["java_val"], label="Java Engine", alpha=0.8, linewidth=2, color='blue')
        ax2.plot(zoom_df.index, zoom_df["python_val"], label="Python Reference", alpha=0.8, linestyle="--", linewidth=2, color='orange')
        ax2.set_title("Zoomed Detail (200s window) - Verifying Overlap")
        ax2.set_xlabel("Time")
        ax2.set_ylabel("Covariance")
        ax2.legend(loc='upper right')
        ax2.grid(True, alpha=0.3)
    else:
        ax2.text(0.5, 0.5, "Dataset too short to zoom", ha='center')

    plt.tight_layout()
    plt.savefig("validation_plot.png")
    log("Saved validation_plot.png (Check the bottom subplot!)")

if __name__ == "__main__":
    main()