import pandas as pd
import numpy as np
import matplotlib.pyplot as plt

print("Loading CSV...")
df = pd.read_csv("../data/epps_test.csv", names=["ts_ns", "symbol", "bid", "ask"], header=0)
df["mid"] = (df["bid"] + df["ask"]) / 2
df["ts"] = pd.to_datetime(df["ts_ns"], unit="ns")

#Pivot
wide = df.pivot_table(index="ts", columns="symbol", values="mid")
wide = wide.ffill()

#Calculate Correlations at different sampling frequencies
freqs = ["500ms", "1s", "2s", "3s", "5s"]
corrs = []

for freq in freqs:
    #Resample to coarser grid
    resampled = wide.resample(freq).last()
    rets =  np.log(resampled).diff()

    #Calculate Correlation Matrix
    corr_matrix = rets.corr()

    #Average off-diagonal correlation
    #(Sum of matrix - Sum of diagonal (1.0s)) / (N*N - N)
    n = corr_matrix.shape[0]
    avg_corr = (corr_matrix.sum().sum() - n) / (n*n - n)

    corrs.append(avg_corr)
    print(f"Freq: {freq} -> Avg Corr: {avg_corr:.4f}")

# Plot Epps Curve
plt.figure(figsize=(8, 5))
plt.plot(freqs, corrs, marker='o')
plt.title("Epps Effect: Correlation vs Sampling Frequency")
plt.xlabel("Sampling Interval (dt)")
plt.ylabel("Average Correlation")
plt.grid(True)
plt.savefig("epps_curve.png")
print("Saved epps_curve.png")