package com.sene.vitor.npcailab;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PerfTest {

    @Test
    void percentileOfNanosInMillis() {
        List<Long> nanos = List.of(1_000_000L, 2_000_000L, 3_000_000L, 4_000_000L);
        assertEquals(4, Perf.percentile(nanos, 0.95));
        assertEquals(2, Perf.percentile(nanos, 0.5));
        assertEquals(0, Perf.percentile(List.of(), 0.95));
    }

    @Test
    void offCostsNothingAndRecordsNothing() {
        assertEquals(0, Perf.start());
        Perf.stop("X", 0);
        Perf.begin();
        long t = Perf.start();
        Perf.stop("X", t);
        Perf.endTick();
        String report = Perf.finish();
        assertTrue(report.contains("1 ticks"));
        assertTrue(report.contains("X"));
        assertEquals(0, Perf.start());
    }
}
