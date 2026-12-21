package com.sene.vitor.npcailab;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * An on-demand profiler for the wolf's per-tick work, reporting average, p95 and max per named part.
 * When off, start returns 0 and stop returns at once, so the calls cost almost nothing left in. Parts
 * with a dot in the name nest inside another part and are left out of the tick total.
 */
public final class Perf {

    private static final double NANOS_PER_MS = 1e6;

    private static volatile boolean on;
    private static final Map<String, Part> parts = new TreeMap<>();
    private static final List<Long> tickTotals = new ArrayList<>();
    private static long tickTotal;

    private static final class Part {
        long calls;
        long totalNanos;
        long maxCallNanos;
        long tickNanos;
        final List<Long> perTick = new ArrayList<>();
    }

    private Perf() {}

    public static boolean on() {
        return on;
    }

    public static long start() {
        return on ? System.nanoTime() : 0;
    }

    public static void stop(String part, long started) {
        if (started == 0 || !on) return;
        long took = System.nanoTime() - started;
        synchronized (parts) {
            Part p = parts.computeIfAbsent(part, k -> new Part());
            p.calls++;
            p.totalNanos += took;
            p.maxCallNanos = Math.max(p.maxCallNanos, took);
            p.tickNanos += took;
            if (isTopLevel(part)) tickTotal += took;
        }
    }

    public static void endTick() {
        if (!on) return;
        synchronized (parts) {
            for (Part p : parts.values()) {
                p.perTick.add(p.tickNanos);
                p.tickNanos = 0;
            }
            tickTotals.add(tickTotal);
            tickTotal = 0;
        }
    }

    public static void begin() {
        synchronized (parts) {
            parts.clear();
            tickTotals.clear();
            tickTotal = 0;
        }
        on = true;
    }

    public static String finish() {
        on = false;
        synchronized (parts) {
            int ticks = tickTotals.size();
            StringBuilder out = new StringBuilder(String.format(
                    "perf: %d ticks, wolf total per tick avg %.3f ms, p95 %.3f ms, max %.3f ms",
                    ticks, avg(tickTotals), percentile(tickTotals, 0.95), max(tickTotals)));
            parts.entrySet().stream()
                    .sorted((a, b) -> Long.compare(b.getValue().totalNanos, a.getValue().totalNanos))
                    .forEach(e -> out.append(line(e.getKey(), e.getValue(), ticks)));
            return out.toString();
        }
    }

    private static String line(String name, Part p, int ticks) {
        double perTickAvg = ticks == 0 ? 0 : p.totalNanos / NANOS_PER_MS / ticks;
        double perCall = p.calls == 0 ? 0 : p.totalNanos / NANOS_PER_MS / p.calls;
        return String.format("%n  %-22s per tick avg %.4f p95 %.4f max %.3f ms | %d calls, %.4f ms/call, max call %.3f ms",
                name + (isTopLevel(name) ? "" : " (inside)"), perTickAvg, percentile(p.perTick, 0.95), max(p.perTick),
                p.calls, perCall, p.maxCallNanos / NANOS_PER_MS);
    }

    private static boolean isTopLevel(String part) {
        return !part.contains(".");
    }

    private static double avg(List<Long> values) {
        return values.isEmpty() ? 0 : values.stream().mapToLong(Long::longValue).sum() / NANOS_PER_MS / values.size();
    }

    private static double max(List<Long> values) {
        return values.stream().mapToLong(Long::longValue).max().orElse(0) / NANOS_PER_MS;
    }

    static double percentile(List<Long> values, double q) {
        if (values.isEmpty()) return 0;
        long[] sorted = values.stream().mapToLong(Long::longValue).toArray();
        Arrays.sort(sorted);
        int index = (int) Math.ceil(q * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(index, sorted.length - 1))] / NANOS_PER_MS;
    }
}
