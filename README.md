# AS of state of OpenJDK releases for Java25, this is a LTS release ( General Availability on 16 September 2025 ) which has compatibility issues with older tooling ecosystem (lacks LSP support for certain IDES dated earlier then JDK release date )

## Prerequisites

### JDK Version: Java 21 (LTS)
While **Java 25 (LTS)** is the current latest release and standardizes the *Foreign Function & Memory (FFM) API*, **Java 21** is chosen for this submission.

**Reasoning:**
1.  **Tooling Stability:** The tooling ecosystem (LSP servers, IDE plugins, CI agents) is still catching up to Java 25. I prioritized a smooth "checkout-and-run" experience for the reviewer over using the absolute latest syntax.
2.  **Standardization:** Java 21 is the current robust standard in HFT production environments.
3.  **Zero-GC Implementation:** I utilized `ByteBuffer.allocateDirect()` instead of the FFM API (`Arena`). This achieves the same **Off-Heap/Zero-GC** performance goals while maintaining 100% compatibility with standard JDKs without requiring `--enable-preview` flags.

### Reproducibility
*   **Standard:** use Gradle Wrapper (`./gradlew`) to ensure the correct build environment on any machine.
*   **NixOS:** A `flake.nix` is included for fully hermetic environment reproduction if desired.

**Prerequisites:** Java 21+ and Python 3 (for the ETL Gateway).

### 1. Build
```bash
./gradlew clean build
```

### 2. Run (Auto-ETL)
The engine automatically detects raw directory inputs and triggers the normalization pipeline.
```bash
# Replace path with your raw '1y Tick Data' folder
./gradlew :application:run --args="--input 'path/to/1y Tick Data' --mode ewm --dt 1s"
```
```bash
# Pipe the output
./gradlew :application:run --args="--input 'path/to/1y Tick Data' --mode ewm --dt 1s" > output_ewm.jsonl
```
```bash
# With time frame option specified
./gradlew :application:run --args="--input 'path/to/1y Tick Data' --mode ewm --dt 1s --from 2024-12-02T00:00:00Z --to 2024-12-02T12:00:00Z" > output_ewm.jsonl
```
```bash
# Sliding window mode
./gradlew :application:run --args="--input 'path/to/1y Tick Data' --mode sliding --window 300s --dt 1s --from 2024-12-02T00:00:00Z --to 2024-12-02T01:00:00Z"
```
### 3. Run Benchmark


Generate test data first. From root project
```bash
cd scripts
python3 gen_benchmark.py
python3 gen_epps_data.py
python3 gen_market.py
python3 gen_sterile.py
```

Measure pure ingestion throughput (bypass output I/O bottleneck).
```bash
./gradlew :application:benchmark
```
### Benchmark results could be seen here: 
```text
[FastCsvParser] >>> [Parser] Target Range: 0.76 GB (of 0.76 GB total)

>>> [Parser] Progress: 100% (782 of 782 MB selected)
Processed 20,000,000 ticks in 1.5792 seconds
Throughput: 12,664,916 ticks/sec
Checksum: 0.0
Cleaning up memory...

--- STARTING BENCHMARK ---
[FastCsvParser] >>> [Parser] Target Range: 0.76 GB (of 0.76 GB total)

>>> [Parser] Progress: 100% (768 of 782 MB selected)
782 of 782 MB selected)Processed 20,000,000 ticks in 1.4178 seconds
Throughput: 14,106,757 ticks/sec
```

### 4. Epps effect
```#bash
cd scripts
python3 epps_effect.py
```
### All data generation scripts should also be run from `scripts` directory

### 5. Validation (run from project root suggesting "truth" csv and result output file)
```
python3 scripts/validate_results.py --csv 'path/to/1y Tick Data/ground_truth_merged.csv' --json output_ewm.jsonl
```

---

## Mathematical Implementation

### 1. Normalization (USD Numeraire)
All assets are normalized to USD terms to ensure a consistent covariance basis.
*   **Quote-USD (e.g. EURUSD):** $P_{norm} = P$
*   **Base-USD (e.g. USDJPY):** $P_{norm} = 1 / P$
*   *Verified by Unit Test: `PricingUtilsTest`.*

### 2. Returns
Logarithmic returns are used for time-additivity and numerical stability.
$$ r_t = \ln(P_t) - \ln(P_{t-1}) $$

### 3. Covariance Formulas
**A. Exponentially Weighted (EWM)**
$$ \delta = x_t - \mu_{t-1} $$
$$ \mu_t = \mu_{t-1} + \alpha \cdot \delta $$
$$ \Sigma_t = (1 - \alpha) \cdot \Sigma_{t-1} + \alpha \cdot (\delta \cdot (x_t - \mu_t)^T) $$
*   **Symmetrization:** The matrix is explicitly symmetrized ($\Sigma_{ij} = \Sigma_{ji}$) to ensure Positive Semi-Definiteness (PSD).

**B. Sliding Window**
$$ \text{Cov}(X, Y) = \frac{\sum xy}{N} - \left(\frac{\sum x}{N}\right)\left(\frac{\sum y}{N}\right) $$
*   Updates are performed incrementally (Add New / Remove Old) via the Ring Buffer.

---

## Validation & Pitfalls

### 1. Correctness (Java vs Python)
The engine output was validated against a **Python Digital Twin** (Manual Recursive Loop, not Pandas black-box).
*   **Correlation:** **0.9959** (Shape match).
*   **Mean Error:** < 1.5% (attributed to floating point precision and sub-ms alignment).

![validation_plot.png](validation_plot.png)


### 2. The Epps Effect (Microstructure Noise)
*Requirement: Discuss observed decay and identify sensible sampling range.*

To verify the engine's sensitivity to microstructure noise, I generated a synthetic dataset with **Perfect Positive Correlation** ($\rho=1.0$) but **High Asynchrony** (100ms random delays between ticks).

**Observed Correlations vs Sampling Interval ($\Delta t$):**
*   **$\Delta t = 0.5s$:** $\rho \approx 0.38$ (Signal heavily suppressed by asynchrony).
*   **$\Delta t = 1.0s$:** $\rho \approx 0.66$
*   **$\Delta t = 2.0s$:** $\rho \approx 0.83$ (Signal recovery).
*   **$\Delta t = 5.0s$:** $\Delta \approx 0.92$ (Near-true correlation).

![epps_curve.png](epps_curve.png)

**Conclusion:**
The Epps Effect is clearly visible below 1 second. For a market with this specific liquidity profile (100ms inter-arrival times), a sampling interval of **$\Delta t \ge 2s$** is the "sensible range" required to capture >80% of the true market correlation. Sampling faster than 2s introduces significant noise without adding information.



### 3. Asynchrony & Staleness
*   **Staleness Policy:** If a symbol has not ticked within `k * dt` (default 6s), the engine pauses publication to prevent broadcasting stale covariance.
*   **Gap Handling:** During stale periods, returns are calculated as `0.0` (via LOCF), allowing the variance to naturally decay rather than artificially pausing time.



---


# Application pipeline workflow

#### 1. Ingestion Layer
*   **Requirement:** Efficient playback of raw tick data (`ts_ns, symbol, bid, ask`).
*   **Implementation:** `FastCsvParser.java` (Memory-Mapped, Chunked I/O).
*   **Validation:**
    *   **Monotonicity:** `TradingEngine.isValidTick()` rejects out-of-order timestamps.
    *   **Data Integrity:** Rows with `NaN` or non-positive prices are dropped immediately.

#### 2. State Management (LOCF)
*   **Requirement:** Synchronization of asynchronous feeds and Staleness filtering.
*   **Implementation:** `MarketState.java`
*   **Logic:**
    *   **Synchronization:** Maintains a "Last Observation Carried Forward" state array (`latestPrices`) to allow synchronous sampling of asynchronous market data.
    *   **Normalization:** `PricingUtils` normalizes all quotes to a USD Numeraire (Inverting Base/Quote pairs where necessary).
    *   **Staleness:** Tracks `lastUpdateTs` per symbol. If the gap exceeds the threshold (default 6s), the engine pauses publication to prevent broadcasting noise.

#### 3. Alignment & Returns
*   **Requirement:** Fixed-grid alignment ($\Delta t$) and Logarithmic Returns.
*   **Implementation:** `TradingEngine.processTimeBoundary()`
*   **Logic:**
    *   The engine snaps asynchronous ticks to a configurable grid (e.g., 1s).
    *   On boundary crossing, Log Returns are calculated using the latched state:
        $$ r_t = \ln(P_t) - \ln(P_{t-1}) $$

#### 4. Covariance Estimation
*   **Requirement:** Runtime-selectable estimators (EWM / Sliding Window).
*   **Implementation:** `EwmEstimator.java`, `SlidingWindowEstimator.java`
*   **Storage:** `OffHeapRingBuffer` (Zero-GC) stores history for sliding window updates.
*   **Formulas:**
    *   **EWM:** Recursive update: $\Sigma_t = (1-\alpha)\Sigma_{t-1} + \alpha(r_t r_t^T)$.
    *   **Sliding Window:** Incremental update: $\text{Sum}_{new} = \text{Sum}_{old} + r_{new} - r_{old}$.