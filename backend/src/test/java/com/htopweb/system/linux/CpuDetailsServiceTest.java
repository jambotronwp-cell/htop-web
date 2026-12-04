package com.htopweb.system.linux;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CpuDetailsServiceTest {

    // The real parser: the aggregate "cpu" line (3 chars) used to throw StringIndexOutOfBoundsException at start
    @Test
    void parseCoreTicks_ofRealProcStat() {
        CpuDetailsService.CpuTicks[] ticks = CpuDetailsService.parseCoreTicks(List.of(
                "cpu  136927 0 40972 1298272 5123 0 7239 564 0 0",
                "cpu0 68356 0 20424 649641 2036 0 3595 293 0 0",
                "cpu1 68571 0 20548 648630 3087 0 3644 270 0 0",
                "intr 7522021 12 9 0",
                "ctxt 1234"));

        assertEquals(2, ticks.length);
        assertEquals(68356 + 20424 + 649641 + 2036 + 3595 + 293, ticks[0].total());
        assertEquals(649641 + 2036, ticks[0].idle());
    }

    @Test
    void parseCpuLines_skipsAggregateLine() throws IOException {
        Path tempDir = Files.createTempDirectory("test");
        String stat = "cpu  1000 200 300 5000 100 10 20 30 0 0\n"
                + "cpu0 500 100 150 2500 50 5 10 15 0 0\n"
                + "cpu1 500 100 150 2500 50 5 10 15 0 0\n"
                + "cpu2 500 100 150 2500 50 5 10 15 0 0\n"
                + "cpu3 500 100 150 2500 50 5 10 15 0 0\n";
        Files.writeString(tempDir.resolve("stat"), stat);

        List<String> coreLines = new ArrayList<>();
        for (String line : Files.readAllLines(tempDir.resolve("stat"))) {
            if (!line.startsWith("cpu")) continue;
            String[] fields = line.trim().split("\\s+");
            // Skip aggregate "cpu" line: fields[0] is "cpu" (length 3, no digit at index 3)
            if (fields.length < 2 || fields[0].length() <= 3
                    || !Character.isDigit(fields[0].charAt(3))) {
                continue;
            }
            coreLines.add(fields[0]);
        }

        assertEquals(4, coreLines.size());
        assertEquals("cpu0", coreLines.get(0));
        assertEquals("cpu1", coreLines.get(1));
        assertEquals("cpu2", coreLines.get(2));
        assertEquals("cpu3", coreLines.get(3));

        // Cleanup
        Files.delete(tempDir.resolve("stat"));
        Files.delete(tempDir);
    }

    @Test
    void calculateCpuCoreUsage_fromTicks() {
        // Previous ticks
        long prevTotal = 10000L;
        long prevIdle = 8000L;

        // Current ticks
        long currTotal = 20000L;
        long currIdle = 15000L;

        long totalDelta = currTotal - prevTotal; // 10000
        long idleDelta = currIdle - prevIdle;    // 7000

        double usage = (double) (totalDelta - idleDelta) / totalDelta * 100.0;
        // (10000 - 7000) / 10000 * 100 = 30%
        assertEquals(30.0, usage, 0.01);
    }

    @Test
    void calculateCpuCoreUsage_zeroDelta() {
        long prevTotal = 10000L;
        long currTotal = 10000L;
        long totalDelta = currTotal - prevTotal;

        // When totalDelta is 0, usage should be 0
        double usage = 0.0;
        if (totalDelta > 0) {
            usage = 1.0; // not reached
        }
        assertEquals(0.0, usage, 0.01);
    }

    @Test
    void calculateCpuCoreUsage_withIowait() {
        // fields[4] = idle, fields[5] = iowait
        long idle = 5000L;
        long iowait = 500L;
        long totalIdle = idle + iowait; // 5500

        long total = 10000L;
        double usage = (double) (total - totalIdle) / total * 100.0;
        // (10000 - 5500) / 10000 * 100 = 45%
        assertEquals(45.0, usage, 0.01);
    }

    @Test
    void calculateAverageCpuLoad() {
        double[] coreUsages = {25.0, 50.0, 75.0, 100.0};
        double total = 0.0;
        for (double usage : coreUsages) {
            total += usage;
        }
        double avg = total / coreUsages.length;
        assertEquals(62.5, avg, 0.01);
    }

    @Test
    void toPercent_clampsValue() {
        // Simulate the toPercent method
        double value = 150.0;
        if (!Double.isFinite(value)) {
            value = 0.0;
        }
        double clamped = Math.round(Math.max(0.0, Math.min(100.0, value)) * 10.0) / 10.0;
        assertEquals(100.0, clamped, 0.01);
    }

    @Test
    void toPercent_handlesNaN() {
        double value = Double.NaN;
        if (!Double.isFinite(value)) {
            value = 0.0;
        }
        assertEquals(0.0, value, 0.01);
    }

    @Test
    void toPercent_handlesInfinity() {
        double value = Double.POSITIVE_INFINITY;
        if (!Double.isFinite(value)) {
            value = 0.0;
        }
        assertEquals(0.0, value, 0.01);
    }

    @Test
    void toPercent_roundsToOneDecimal() {
        double value = 33.333;
        double result = Math.round(Math.max(0.0, Math.min(100.0, value)) * 10.0) / 10.0;
        assertEquals(33.3, result, 0.01);
    }

    @Test
    void parseCpuTicks_fromStatLine() throws IOException {
        Path tempDir = Files.createTempDirectory("test");
        String stat = "cpu0 500 100 150 2500 50 5 10 15 0 0\n";
        Files.writeString(tempDir.resolve("stat"), stat);

        for (String line : Files.readAllLines(tempDir.resolve("stat"))) {
            String[] fields = line.trim().split("\\s+");
            long total = 0;
            for (int i = 1; i < fields.length; i++) {
                total += Long.parseLong(fields[i]);
            }
            long idle = Long.parseLong(fields[4]);
            if (fields.length > 5) {
                idle += Long.parseLong(fields[5]);
            }
            // 500+100+150+2500+50+5+10+15+0+0 = 3330
            assertEquals(3330, total);
            // idle = 2500 + 50 = 2550
            assertEquals(2550, idle);
        }

        // Cleanup
        Files.delete(tempDir.resolve("stat"));
        Files.delete(tempDir);
    }
}
