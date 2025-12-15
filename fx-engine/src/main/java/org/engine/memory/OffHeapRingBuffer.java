package org.engine.memory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * High-Performance Fixed-Size Circular Buffer (Off-Heap).
 *
 * Storage Layout (Per Slot):
 * [ Timestamp (8b) | Return_0 (8b) ... Return_8 (8b) ]
 * Total: 80 bytes per slot.
 */
public class OffHeapRingBuffer {

    // 8 bytes timestamp + 9 doubles (72 bytes) = 80 bytes
    public static final int SLOT_SIZE = 8 + (9 * 8);
    private static final int OFFSET_TS = 0;
    private static final int OFFSET_RETURNS = 8;

    private final ByteBuffer data;
    private final int capacity;
    private final int mask;

    private long headSequence = -1;   //Monotonically increasing sequence ID (cursor)

    public OffHeapRingBuffer(int capacity) {
        // Enforce Power of Two for fast bitwise wrapping
        if (Integer.bitCount(capacity) != 1) {
            throw new IllegalArgumentException("Capacity must be power of 2 (e.g. 1024, 4096)");
        }
        this.capacity = capacity;
        this.mask = capacity - 1;

        // Allocate Off-Heap (Zero GC)
        // Order.nativeOrder() is CRITICAL for performance on x86/ARM
        this.data = ByteBuffer.allocateDirect(capacity * SLOT_SIZE)
                .order(ByteOrder.nativeOrder());
    }

    /**
     * Reserves the next slot and returns its sequence ID.
     */
    public long nextSlot() {
        headSequence++;
        return headSequence;
    }


    public void writeTimestamp(long sequence, long tsNs) {
        int offset = (int) (sequence & mask) * SLOT_SIZE + OFFSET_TS;
        data.putLong(offset, tsNs);
    }

    public void writeReturn(long sequence, int symbolId, double val) {
        int offset = (int) (sequence & mask) * SLOT_SIZE + OFFSET_RETURNS + (symbolId * 8);
        data.putDouble(offset, val);
    }

    public long readTimestamp(long sequence) {
        int offset = (int) (sequence & mask) * SLOT_SIZE + OFFSET_TS;
        return data.getLong(offset);
    }

    public double readReturn(long sequence, int symbolId) {
        int offset = (int) (sequence & mask) * SLOT_SIZE + OFFSET_RETURNS + (symbolId * 8);
        return data.getDouble(offset);
    }

    public int capacity() {
        return capacity;
    }

    public long head() {
        return headSequence;
    }
}
