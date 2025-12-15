package org.test.application.io;

import org.engine.Logger;
import org.engine.LoggerFactory;
import org.engine.api.TickConsumer;
import org.engine.memory.SymbolMap;

import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public class FastCsvParser {
    private static final Logger console = LoggerFactory.getLogger(FastCsvParser.class);
    
    private static final String EXPECTED_HEADER = "ts_ns,symbol,bid,ask";
    private static final long CHUNK_SIZE = 256 * 1024 * 1024;
    private static final int PROGRESS_UPDATE_MASK = 16 * 1024 * 1024; // Update every ~16MB

    //Powers of 10 for fast double parsing
    private static final double[] POWERS_OF_10 = {
            1.0, 10.0, 100.0, 1000.0, 10000.0, 100000.0, 1000000.0, 10000000.0, 100000000.0
    };

    /** performs binary search to find matching entry date*/
    public void parse(Path path, TickConsumer consumer, long startFilterNs, long endFilterNs) throws IOException {
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ)) {
            long fileSize = channel.size();
            long position = 0;

            //1.Binary Search Start
            long startPos = 0;
            if (startFilterNs > 0) {
                console.info(">>> [Parser] Seek Start... ");
                long seekStart = System.nanoTime();
                startPos = findStartOffset(channel, startFilterNs);
                double seekTime = (System.nanoTime() - seekStart) / 1e9;
                console.info("Done in %.3fs. Jumped to %.2f GB\n", seekTime, startPos / 1_073_741_824.0);
            }

            //2.Binary Search End
            long endPos = fileSize;
            if (endFilterNs < Long.MAX_VALUE) {
                console.info(">>> [Parser] Seek End...   ");
                endPos = findStartOffset(channel, endFilterNs);
                console.info("Found.");
            }

            long totalJobBytes = endPos - startPos;
            if (totalJobBytes <= 0) totalJobBytes = 1;

            console.info(">>> [Parser] Target Range: %.2f GB (of %.2f GB total)%n",
                    totalJobBytes / 1_073_741_824.0, fileSize / 1_073_741_824.0);

            position = startPos;

            if (position == 0) {
                MappedByteBuffer headerBuffer = channel.map(FileChannel.MapMode.READ_ONLY, 0, Math.min(fileSize, 1024));
                if (headerBuffer.hasRemaining()) {
                    String header = readLine(headerBuffer);
                    if (!header.trim().equalsIgnoreCase(EXPECTED_HEADER)) {
                        throw new IllegalArgumentException("Schema Mismatch! Expected: " + EXPECTED_HEADER);
                    }
                }
            }

            while (position < endPos) {
                printRelativeProgress(position - startPos, totalJobBytes);

                long size = Math.min(CHUNK_SIZE, fileSize - position);
                MappedByteBuffer buffer = channel.map(FileChannel.MapMode.READ_ONLY, position, size);

                //Handle split lines
                int limit = buffer.limit();
                int backTrack = 0;
                if (position + size < fileSize) {
                    for (int i = limit - 1; i >= 0; i--) {
                        byte b = buffer.get(i);
                        if (b == '\n') {
                            limit = i + 1;
                            backTrack = (int) (size - limit);
                            break;
                        }
                    }
                    buffer.limit(limit);
                }

                if (position == 0) readLine(buffer);

                //HOT PATH
                boolean keepGoing = parseBuffer(buffer, consumer, startFilterNs, endFilterNs, position - startPos, totalJobBytes);

                position += (size - backTrack);

                if (!keepGoing || position >= endPos) {
                    break;
                }
            }

            printRelativeProgress(totalJobBytes, totalJobBytes);
        }
    }

    private boolean parseBuffer(MappedByteBuffer buffer, TickConsumer consumer, long startNs, long endNs, long globalOffset, long totalSize) {
        int bytesSinceReport = 0;

        while (buffer.hasRemaining()) {

            // Progress Update
            int currentPos = buffer.position();
            if (currentPos > bytesSinceReport + PROGRESS_UPDATE_MASK) {
                printRelativeProgress(globalOffset + currentPos, totalSize);
                bytesSinceReport = currentPos;
            }

            long ts = parseLong(buffer);
            consumeComma(buffer);

            // Fast Skip
            if (ts < startNs) {
                consumeLine(buffer);
                continue;
            }
            if (ts >= endNs) {
                return false;
            }

            // 2. Symbol (Zero-GC)
            int symbolId = parseSymbolFast(buffer);
            consumeComma(buffer);

            // 3. Bid (Fast Double)
            double bid = parseDoubleFast(buffer);
            consumeComma(buffer);

            // 4. Ask (Fast Double)
            double ask = parseDoubleFast(buffer);

            consumeNewLine(buffer);

            if (bid > 0 && ask > 0 && symbolId != -1) {
                consumer.accept(ts, symbolId, bid, ask);
            }
        }
        return true;
    }

    /**
     * Checks 1st and 4th char to find matching pairs
     * Unknown symbol is getting skipped
     * */
    private int parseSymbolFast(MappedByteBuffer buffer) {
        byte first = buffer.get();
        int id = -1;

        switch (first) {
            case 'E': id = SymbolMap.EURUSD; break;
            case 'G': id = SymbolMap.GBPUSD; break;
            case 'A': id = SymbolMap.AUDUSD; break;
            case 'N': id = SymbolMap.NZDUSD; break;
            case 'U':
                buffer.position(buffer.position() + 2); // Skip 'S','D'
                byte fourth = buffer.get();
                if (fourth == 'J') id = SymbolMap.USDJPY;
                else if (fourth == 'N') id = SymbolMap.USDNOK;
                else if (fourth == 'S') id = SymbolMap.USDSEK;
                else if (fourth == 'C') {
                    byte fifth = buffer.get();
                    if (fifth == 'A') id = SymbolMap.USDCAD;
                    else id = SymbolMap.USDCHF;
                    buffer.position(buffer.position() + 1);
                    return id;
                }
                buffer.position(buffer.position() + 2); // Skip 5,6
                return id;
            default:
                while(buffer.hasRemaining() && buffer.get() != ',') {}
                buffer.position(buffer.position() - 1);
                return -1;
        }
        // Skip remaining chars for standard non-USD pairs
        buffer.position(buffer.position() + 5);
        return id;
    }

    private double parseDoubleFast(MappedByteBuffer buffer) {
        long value = 0;
        int decimalPlaces = -1;

        while (buffer.hasRemaining()) {
            byte b = buffer.get();
            if (b >= '0' && b <= '9') {
                value = (value * 10) + (b - '0');
                if (decimalPlaces >= 0) decimalPlaces++;
            } else if (b == '.') {
                decimalPlaces = 0;
            } else {
                buffer.position(buffer.position() - 1);
                break;
            }
        }
        if (decimalPlaces > 0 && decimalPlaces < POWERS_OF_10.length) {
            return value / POWERS_OF_10[decimalPlaces];
        }
        return (double) value;
    }


    private long parseLong(MappedByteBuffer buffer) {
        long res = 0;
        while (buffer.hasRemaining()) {
            byte b = buffer.get();
            if (b >= '0' && b <= '9') {
                res = res * 10 + (b - '0');
            } else {
                buffer.position(buffer.position() - 1);
                return res;
            }
        }
        return res;
    }

    private void consumeComma(MappedByteBuffer buffer) {
        if (buffer.hasRemaining() && buffer.get() != ',') {}
    }

    private void consumeNewLine(MappedByteBuffer buffer) {
        if (!buffer.hasRemaining()) return;
        byte b = buffer.get();
        if (b == '\r') {
            if (buffer.hasRemaining()) buffer.get();
        }
    }

    private void consumeLine(MappedByteBuffer buffer) {
        while (buffer.hasRemaining()) {
            byte b = buffer.get();
            if (b == '\n') break;
        }
    }

    private String readLine(MappedByteBuffer buffer) {
        StringBuilder sb = new StringBuilder();
        while (buffer.hasRemaining()) {
            char c = (char) buffer.get();
            if (c == '\n') break;
            if (c != '\r') sb.append(c);
        }
        return sb.toString();
    }

    private void printRelativeProgress(long processed, long total) {
        if (total == 0) return;
        int percent = (int) ((processed * 100) / total);
        double procMB = processed / (1024.0 * 1024.0);
        double totalMB = total / (1024.0 * 1024.0);

        console.progress("\r>>> [Parser] Progress: %3d%% (%.0f of %.0f MB selected)", percent, procMB, totalMB);
    }

    /** Binary search implementation */
    private long findStartOffset(FileChannel channel, long targetTsNs) throws IOException {
        long low = 0;
        long high = channel.size();
        java.nio.ByteBuffer searchBuf = java.nio.ByteBuffer.allocate(1024);
        long lastGoodPos = 0;
        int iterations = 0;

        while (low < high && iterations++ < 64) {
            long mid = (low + high) / 2;
            channel.position(mid);
            searchBuf.clear();
            if (channel.read(searchBuf) == -1) break;
            searchBuf.flip();

            int offset = 0;
            if (mid > 0) {
                while (offset < searchBuf.limit()) {
                    if (searchBuf.get(offset++) == '\n') break;
                }
            }
            if (offset >= searchBuf.limit()) break;

            long ts = -1;
            try {
                long res = 0;
                boolean digit = false;
                for(int i=offset; i<searchBuf.limit(); i++) {
                    byte b = searchBuf.get(i);
                    if(b >= '0' && b <= '9') { res = res*10 + (b-'0'); digit=true; }
                    else if(b == ',') { ts = digit ? res : -1; break; }
                }
            } catch (Exception e) { high = mid; continue; }

            if (ts != -1 && ts < targetTsNs) {
                lastGoodPos = mid + offset;
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return lastGoodPos;
    }
}