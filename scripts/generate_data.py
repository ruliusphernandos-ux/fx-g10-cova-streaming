# scripts/generate_data.py
import time

filename = "../data/benchmark_10m.csv"
lines = 10_000_000

print(f"Generating {lines} ticks to {filename}...")

start = time.time()
with open(filename, "w") as f:
    f.write("ts_ns,symbol,bid,ask\n")
    # Write a chunk of valid G10 pairs
    chunk = ""
    ts = 1730000000000000000
    for i in range(10000): # Build a 10k block
        chunk += f"{ts},EURUSD,1.0500,1.0501\n"
        chunk += f"{ts+1},USDJPY,150.00,150.01\n"
        ts += 2

    # Repeat the block 1000 times (10M lines)
    for _ in range(1000):
        f.write(chunk)

print(f"Done in {time.time() - start:.2f}s")