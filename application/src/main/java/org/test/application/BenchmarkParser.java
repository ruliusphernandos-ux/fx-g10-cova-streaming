package org.test.application;

import org.test.application.io.FastCsvParser;

import java.nio.file.Path;

public class BenchmarkParser {
    private static final String MARKET_DATA_BENCHMARK_10M = "data/benchmark_test_10m.csv";

    public static void main(String[] args) throws Exception {
        Path path = Path.of(MARKET_DATA_BENCHMARK_10M);

        if (!path.toFile().exists()) {
            System.err.println("Please run scripts/generate_data.py first!");
            return;
        }

        System.out.println("Warming up JVM...");
        runTest(path, true); // Warmup run (trigger JIT)

        System.out.println("Cleaning up memory...");
        System.gc();
        Thread.sleep(1000); // Give the GC a second to breathe

        System.out.println("\n--- STARTING BENCHMARK ---");
        runTest(path, false);
    }

    /**
     * Adds up checksum to ensure calculation wasn't skipped.
     * */
    private static void runTest(Path path, boolean warmup) throws Exception {
        FastCsvParser parser = new FastCsvParser();

        // Use a "Blackhole" consumer (JIT might optimize this away if aren't careful,
        long[] counter = {0};
        double[] checksum = {0.0};

        long start = System.nanoTime();

        parser.parse(path, (ts, id, bid, ask) -> {
            counter[0]++;
            if (!warmup) {
                checksum[0] += bid;
            }
        }, 0, Long.MAX_VALUE);

        long end = System.nanoTime();
        long durationNs = end - start;
        double seconds = durationNs / 1_000_000_000.0;
        long ticks = counter[0];


        System.out.printf("\nProcessed %,d ticks in %.4f seconds%n", ticks, seconds);
        System.out.printf("Throughput: %,.0f ticks/sec%n", ticks / seconds);
        System.out.println("Checksum: " + checksum[0]);

    }
}