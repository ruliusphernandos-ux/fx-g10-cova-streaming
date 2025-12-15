package org.engine;

/**
 * The user-facing Logger API.
 * Provides context-aware logging and separates Data from Logs.
 * Provides strict control over I/O buffering to hit the throughput targets. Standard System.out is unbuffered and becomes the bottleneck.
 */
public class Logger {
    private final FastConsole console;
    private final String prefix;

    // Package-private: Created by LoggerFactory only
    Logger(FastConsole console, String contextName) {
        this.console = console;
        this.prefix = FastConsole.CYAN + "[" + contextName + "]" + FastConsole.RESET + " ";
    }

    /**
     * INFO: Prints to stderr (visible immediately).
     */
    public void info(String msg) {
        console.rawLog(prefix + msg);
    }

    public void info(String format, Object... args) {
        console.rawPrintf(prefix + format + "%n", args);
    }

    /**
     * PROGRESS: Prints to stderr without newline (Yellow).
     */
    public void progress(String format, Object... args) {
        console.rawPrintf(FastConsole.YELLOW + format + FastConsole.RESET, args);
    }

    /**
     * SUCCESS: Prints to stderr (Green).
     */
    public void success(String msg) {
        console.rawLog(FastConsole.GREEN + ">>> " + msg + FastConsole.RESET);
    }

    /**
     * DATA: Prints to stdout (Buffered).
     * for JSON output only.
     */
    public void data(String json) {
        console.rawData(json);
    }
}