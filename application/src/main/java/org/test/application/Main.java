package org.test.application;

import org.engine.LoggerFactory;
import org.engine.TradingEngine;
import org.test.application.config.ConfigLoader;
import org.engine.Logger;
import org.test.application.io.FastCsvParser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;


public class Main {
    public static void main(String[] args) throws Exception {
        LoggerFactory.init();
        // 1. Init Fast Console (try-with-resources ensures flush at end)
        try {
            Logger console = LoggerFactory.getLogger(Main.class);

            var ctx = ConfigLoader.load(args);
            Path rawInput = ctx.inputPath();

            // Pass console to resolveInput so it can info
            Path effectiveInput = resolveInput(rawInput, console);

            console.info(">>> Starting Engine");
            console.info(">>> Input: " + effectiveInput);
            console.info(">>> Mode:  " + (ctx.config().windowSizeTicks() > 0 ? "Sliding" : "EWM"));

            // Pass console to Parser
            FastCsvParser parser = new FastCsvParser();

            // Pass console to Engine
            try (TradingEngine engine = new TradingEngine(ctx.config())) {
                long start = System.nanoTime();

                parser.parse(effectiveInput, (ts, id, bid, ask) -> {
                    if (ts >= ctx.startNs() && ts < ctx.endNs()) {
                        engine.accept(ts, id, bid, ask);
                    }
                }, ctx.startNs(), ctx.endNs());

                long end = System.nanoTime();
                double seconds = (end - start) / 1e9;
                console.info(String.format(">>> Done. Processed in %.4f s", seconds));
            }
        } finally {
            LoggerFactory.close(); // 3. Close
        }
    }

    /**
     * Handles Raw Directory vs Clean File logic.
     */
    private static Path resolveInput(Path input, Logger console) throws Exception {
        // Case A: It's a file. Assume it's ready to go.
        if (Files.isRegularFile(input)) {
            return input;
        }

        // Case B: It's a directory (The "1y Tick Data" folder).
        if (Files.isDirectory(input)) {
            console.info(">>> [Gateway] Raw Directory detected. Checking for normalized cache...");

            // Define a cache file location
            Path cacheFile = input.resolve("ground_truth_merged.csv");

            // If it exists and is not empty, use it (Cache Hit)
            if (Files.exists(cacheFile) && Files.size(cacheFile) > 0) {
                console.info(">>> [Gateway] Cache Hit. Using existing normalized file.");
                return cacheFile;
            }

            // Cache Miss -> Run Python
            console.info(">>> [Gateway] Cache Miss. Launching ETL Pipeline (this may take a few minutes)...");
            runEtlScript(input, cacheFile, console);

            return cacheFile;
        }

        throw new IllegalArgumentException("Input path not found: " + input);
    }

    private static void runEtlScript(Path inputDir, Path outputFile, Logger console) throws Exception {
        // Assume script is in 'scripts/' relative to project root
        // If running via Gradle, working dir is project root.
        File script = new File("scripts/prepare_data_stream.py");
        if (!script.exists()) {
            throw new RuntimeException("ETL Script not found at: " + script.getAbsolutePath());
        }

        ProcessBuilder pb = new ProcessBuilder(
                "python3",
                script.getPath(),
                "--input", inputDir.toAbsolutePath().toString(),
                "--output", outputFile.toAbsolutePath().toString()
        );

        // Show Python output in Java console
        pb.inheritIO();

        Process p = pb.start();
        int exitCode = p.waitFor();

        if (exitCode != 0) {
            throw new RuntimeException("ETL Pipeline failed with exit code: " + exitCode);
        }
        console.info(">>> [Gateway] Normalization Complete.");
    }
}