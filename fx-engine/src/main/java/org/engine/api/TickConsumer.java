package org.engine.api;

/**
 * Functional interface for ingesting ticks.
 * The Engine implements this;
 * The Parser calls this
 */
@FunctionalInterface
public interface TickConsumer {
    void accept(long tsNs, int symbolId, double bid, double ask);
}
