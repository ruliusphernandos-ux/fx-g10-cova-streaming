package org.test.application.config;

import org.engine.api.EngineConfig;
import org.test.application.util.TimeUtils;
import picocli.CommandLine;
import picocli.CommandLine.Option;

import java.nio.file.Path;

public class ConfigLoader {

    public static class CliArgs {
        @Option(names = "--input", required = true, description = "Path to CSV file")
        public String inputPath;

        @Option(names = "--from", description = "Start Time (ISO-8601)")
        public String fromTime;

        @Option(names = "--to", description = "End Time (ISO-8601)")
        public String toTime;

        @Option(names = "--dt", defaultValue = "1s", description = "Cadence (e.g. 1s)")
        public String dt;

        @Option(names = "--mode", defaultValue = "ewm", description = "ewm or sliding")
        public String mode;

        @Option(names = "--half-life", defaultValue = "60s")
        public String halfLife;

        @Option(names = "--window", defaultValue = "300s")
        public String window;

        @Option(names = "--stale", defaultValue = "6s")
        public String stale;
    }

    public static record LoadedContext(EngineConfig config, Path inputPath, long startNs, long endNs) {}

    public static LoadedContext load(String[] args) {
        CliArgs cli = new CliArgs();
        new CommandLine(cli).parseArgs(args);

        // 1. Parse Times
        long dtNs = TimeUtils.parseDurationNs(cli.dt);
        long staleNs = TimeUtils.parseDurationNs(cli.stale);
        long startNs = TimeUtils.parseTimeNs(cli.fromTime);
        long endNs = (cli.toTime != null) ? TimeUtils.parseTimeNs(cli.toTime) : Long.MAX_VALUE;

        // 2. Math Configuration
        double alpha = 0.0;
        int windowTicks = 0;

        if ("ewm".equalsIgnoreCase(cli.mode)) {
            long hlNs = TimeUtils.parseDurationNs(cli.halfLife);
            // Alpha formula: 1 - exp(-ln2 * dt / half_life)
            alpha = 1.0 - Math.exp(-Math.log(2) * dtNs / (double) hlNs);
        } else {
            long winNs = TimeUtils.parseDurationNs(cli.window);
            windowTicks = (int) (winNs / dtNs);
        }

        // 3. Create Domain Config
        // Note: passing alpha AND windowTicks. The engine uses one based on mode.
        // But wait, our EngineConfig needs to know the mode too?
        // Let's treat windowTicks > 0 as "Sliding Mode" inside the engine
        // OR update EngineConfig to have a flag.
        // For now, let's assume if mode is sliding, we pass windowTicks, else 0.
        if ("ewm".equalsIgnoreCase(cli.mode)) {
            windowTicks = 0; // Signal to use EWM
        }

        EngineConfig config = new EngineConfig(dtNs, alpha, windowTicks, staleNs);

        return new LoadedContext(config, Path.of(cli.inputPath), startNs, endNs);
    }
}
