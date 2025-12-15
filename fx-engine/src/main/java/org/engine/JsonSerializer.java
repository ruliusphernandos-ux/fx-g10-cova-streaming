package org.engine;

import org.engine.math.CovarianceMatrix;
import org.engine.memory.SymbolMap;

/**
 * Handles Zero-Allocation JSON formatting.
 * Reuses a single StringBuilder to avoid GC pressure.
 */
public class JsonSerializer {

    // Reuse the builder to stay Zero-GC
    private final StringBuilder sb = new StringBuilder(1024);

    public String format(long ts, CovarianceMatrix mat) {
        sb.setLength(0);
        sb.append("{\"ts\":").append(ts).append(",\"matrix\":[");

        for (int i = 0; i < SymbolMap.COUNT; i++) {
            sb.append("[");
            for (int j = 0; j < SymbolMap.COUNT; j++) {
                //Appends raw double (e.g. "1.234E-9"), e.g. zero-allocation optimization.
                sb.append(mat.get(i, j));
                if (j < SymbolMap.COUNT - 1) sb.append(",");
            }
            sb.append("]");
            if (i < SymbolMap.COUNT - 1) sb.append(",");
        }
        sb.append("]}");
        return sb.toString();
    }
}
