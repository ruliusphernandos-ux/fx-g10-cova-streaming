package org.engine;

import java.io.BufferedOutputStream;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;

/**
 * Low-level I/O Manager.
 * Handles the raw streams. Application code should not touch this directly;
 * use Logger instead.
 */
public class FastConsole implements AutoCloseable {

    // ANSI Colors
    public static final String RESET  = "\u001B[0m";
    public static final String CYAN   = "\u001B[36m"; // Info
    public static final String YELLOW = "\u001B[33m"; // Progress
    public static final String GREEN  = "\u001B[32m"; // Success

    // 64KB Buffer for JSON output
    private static final int BUFFER_SIZE = 64 * 1024;

    private final PrintStream dataOut; // stdout (Buffered)
    private final PrintStream logOut;  // stderr (Unbuffered)

    public FastConsole() {
        // 1. Data Stream (stdout) -> Heavily Buffered
        this.dataOut = new PrintStream(
                new BufferedOutputStream(new FileOutputStream(FileDescriptor.out), BUFFER_SIZE),
                false
        );

        // 2. Log Stream (stderr) -> Immediate Flush
        this.logOut = System.err;
    }

    // --- Internal Methods used by Logger ---

    void rawLog(String msg) {
        logOut.println(msg);
        logOut.flush();
    }

    void rawPrintf(String format, Object... args) {
        logOut.printf(format, args);
        logOut.flush();
    }

    void rawData(String data) {
        dataOut.println(data);
        // Do NOT flush here. We want buffering for speed.
    }

    @Override
    public void close() {
        dataOut.flush();
        logOut.flush();
    }
}