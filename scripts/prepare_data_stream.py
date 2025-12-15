import argparse
import pandas as pd
import glob
import os
import subprocess
import sys
import time
import heapq
import shutil
from multiprocessing import Pool, cpu_count
from contextlib import ExitStack

# --- CONFIGURATION ---
DATE_FORMAT = "%Y.%m.%d %H:%M:%S.%f"
CHUNK_SIZE = 2_000_000

def log_to_stderr(msg):
    sys.stderr.write(msg + "\n")
    sys.stderr.flush()

def process_file(args):
    """
    Worker: Reads raw CSV, parses dates, writes to temp CSV (sorted by nature of input).
    """
    input_path, temp_dir = args
    filename = os.path.basename(input_path)
    symbol = filename.split("_")[0]
    output_path = os.path.join(temp_dir, f"{symbol}.tmp")

    try:
        mode = 'w'
        # engine='c' for speed
        for chunk in pd.read_csv(input_path, header=None, names=["dt_str", "bid", "ask"],
                                 usecols=[0,1,2], chunksize=CHUNK_SIZE, engine='c'):

            chunk["ts_ns"] = pd.to_datetime(chunk["dt_str"], format=DATE_FORMAT).astype("int64")
            chunk["symbol"] = symbol

            # Write only the columns we need
            chunk.to_csv(output_path, index=False, header=False, mode=mode,
                         columns=["ts_ns", "symbol", "bid", "ask"])
            mode = 'a'

        return True
    except Exception as e:
        with open(os.path.join(temp_dir, "error.log"), "a") as f:
            f.write(f"{symbol} FAILED: {e}\n")
        return False

def get_dir_size(path):
    total = 0
    if not os.path.exists(path): return 0
    with os.scandir(path) as it:
        for entry in it:
            if entry.is_file():
                total += entry.stat().st_size
    return total

def merge_files_python(input_files, output_file):
    """
    Cross-platform K-Way Merge using Python's heapq.
    Works on Windows, Linux, Mac.
    """
    log_to_stderr(f"[ETL] performing Python K-Way Merge on {len(input_files)} files...")

    with ExitStack() as stack:
        # Open all temp files simultaneously
        files = [stack.enter_context(open(fn, 'r')) for fn in input_files]

        # heapq.merge effectively "zips" sorted iterators
        # Since timestamps (col 0) are 19-digit integers, string comparison works correctly!
        # This avoids the overhead of int() parsing during the merge.
        with open(output_file, 'a') as f_out:
            for line in heapq.merge(*files):
                f_out.write(line)

def merge_files_linux(input_files, output_file, num_cores):
    """
    Ultra-fast merge using Unix 'sort'.
    """
    log_to_stderr(f"[ETL] performing Unix Sort Merge...")
    sort_cmd = ["sort", "--merge", "-t,", "-k1n", "--parallel=" + str(num_cores), "-o", output_file] + input_files
    subprocess.run(sort_cmd, check=True)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()

    input_dir = args.input
    output_final = args.output
    temp_dir = output_final + "_parts"

    # Validation
    if not os.path.isdir(input_dir):
        log_to_stderr(f"[ETL] Error: Input not found: {input_dir}")
        sys.exit(1)

    files = glob.glob(os.path.join(input_dir, "*.csv"))
    if not files:
        log_to_stderr("[ETL] No CSV files found.")
        sys.exit(1)

    total_input_bytes = sum(os.path.getsize(f) for f in files)
    estimated_output_bytes = total_input_bytes * 0.65

    os.makedirs(temp_dir, exist_ok=True)
    os.makedirs(os.path.dirname(output_final), exist_ok=True)

    num_cores = min(cpu_count(), len(files))
    log_to_stderr(f"[ETL] Pipeline: {len(files)} files on {num_cores} cores.")

    start_time = time.time()
    worker_args = [(f, temp_dir) for f in files]
    pool = Pool(num_cores)

    # 1. Parallel Parse
    async_result = pool.map_async(process_file, worker_args)

    while not async_result.ready():
        time.sleep(0.5)
        current_size = get_dir_size(temp_dir)
        percent = min(int((current_size / estimated_output_bytes) * 100), 99)
        gb_done = current_size / (1024**3)
        elapsed = time.time() - start_time
        speed = (current_size / (1024**2)) / elapsed if elapsed > 0 else 0
        sys.stderr.write(f"\r[ETL] Parsing: {percent:3d}% ({gb_done:5.2f} GB) - {speed:5.1f} MB/s")
        sys.stderr.flush()

    sys.stderr.write("\n")
    pool.close()
    pool.join()

    if not all(async_result.get()):
        log_to_stderr("[ETL] Errors occurred. Check logs.")
        sys.exit(1)

    log_to_stderr(f"[ETL] Parse Phase done in {time.time() - start_time:.1f}s. Merging...")

    # 2. Merge Phase
    header_file = os.path.join(temp_dir, "header.csv")
    with open(header_file, "w") as f:
        f.write("ts_ns,symbol,bid,ask\n")

    body_file = os.path.join(temp_dir, "body.csv")
    tmp_files = glob.glob(os.path.join(temp_dir, "*.tmp"))

    try:
        # 3. Choose Merge Strategy based on OS
        if os.name == 'posix':
            # Linux/Mac -> Use fast 'sort'
            try:
                merge_files_linux(tmp_files, body_file, num_cores)
            except Exception:
                # Fallback if 'sort' is missing or behaves weirdly
                log_to_stderr("[ETL] Unix sort failed, falling back to Python merge...")
                merge_files_python(tmp_files, body_file)
        else:
            # Windows -> Use Python merge
            merge_files_python(tmp_files, body_file)

        # 4. Final Cat (Python implementation for cross-platform safety)
        # Replacing 'cat' command which doesn't exist on Windows
        log_to_stderr("[ETL] Finalizing...")
        with open(output_final, 'wb') as fout:
            with open(header_file, 'rb') as fin:
                shutil.copyfileobj(fin, fout)
            with open(body_file, 'rb') as fin:
                shutil.copyfileobj(fin, fout)

        # Cleanup
        shutil.rmtree(temp_dir)

        final_size = os.path.getsize(output_final) / (1024**3)
        total_time = time.time() - start_time
        log_to_stderr(f"[ETL] SUCCESS. Final: {final_size:.2f} GB in {total_time:.1f}s")

    except Exception as e:
        log_to_stderr(f"[ETL] Merge failed: {e}")
        sys.exit(1)

if __name__ == "__main__":
    main()