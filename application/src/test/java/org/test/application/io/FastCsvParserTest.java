package org.test.application.io;

import org.engine.Logger;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

class FastCsvParserTest {

    @Test
    void parse_ValidFile_ParsesCorrectRowsAndSkipsBadOnes() throws Exception {
        FastCsvParser parser = new FastCsvParser();
        List<CapturedTick> ticks = new ArrayList<>();

        Path path = Paths.get(getClass().getClassLoader().getResource("test_ticks.csv").toURI());

        parser.parse(path, (ts, id, bid, ask) -> {
            System.out.println("Captured: " + id + " Bid: " + bid);
            ticks.add(new CapturedTick(ts, id, bid, ask));
        }, 0, Long.MAX_VALUE);

        //expect only 2 valid ticks (EURUSD and USDJPY)
        Assertions.assertEquals(2, ticks.size(), "Should have filtered out negative prices and unknown symbols");

        // Verify EURUSD (first row)
        CapturedTick t1 = ticks.get(0);
        Assertions.assertEquals(1730000000000000000L, t1.ts);
        Assertions.assertEquals(0, t1.symbolId); //Assuming SymbolMap.EURUSD == 0
        Assertions.assertEquals(1.0500, t1.bid);

        // Verify USDJPY (second row)
        CapturedTick t2 = ticks.get(1);
        Assertions.assertEquals(1, t2.symbolId); //Assuming SymbolMap.USDJPY == 1
    }


    //record to store results for assertion
    record CapturedTick(long ts, int symbolId, double bid, double ask) {}
}
