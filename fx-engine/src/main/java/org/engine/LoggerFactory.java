package org.engine;

public class LoggerFactory {

    private static FastConsole GLOBAL_CONSOLE;

    /**
     * Initializes the global console. Should've called at start of Main.
     */
    public static void init() {
        if (GLOBAL_CONSOLE == null) {
            GLOBAL_CONSOLE = new FastConsole();
        }
    }

    /**
     * Flushes and closes streams. Should've called in finally block of Main.
     */
    public static void close() {
        if (GLOBAL_CONSOLE != null) {
            GLOBAL_CONSOLE.close();
        }
    }

    /**
     * Creates a named logger.
     * Has unit tests fallback (don't crash if init() wasn't called)
     */
    public static Logger getLogger(Class<?> clazz) {
        if (GLOBAL_CONSOLE == null) {
            return new Logger(new FastConsole(), clazz.getSimpleName());
        }
        return new Logger(GLOBAL_CONSOLE, clazz.getSimpleName());
    }
}