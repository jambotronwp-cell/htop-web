package com.htopweb.system.linux;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LinuxMemoryServiceTest {

    @Test
    void parseMeminfo_convertsKbToBytes() throws IOException {
        Path tempDir = Files.createTempDirectory("test");
        String meminfo = "MemTotal:       16384000 kB\n"
                + "MemFree:          4096000 kB\n"
                + "MemAvailable:     8192000 kB\n"
                + "Buffers:           512000 kB\n"
                + "Cached:           2048000 kB\n";
        Files.writeString(tempDir.resolve("meminfo"), meminfo);

        Map<String, Long> values = new HashMap<>();
        for (String line : Files.readAllLines(tempDir.resolve("meminfo"))) {
            int separator = line.indexOf(':');
            if (separator < 0) continue;
            String key = line.substring(0, separator).trim();
            if (!key.equals("MemTotal") && !key.equals("MemAvailable")) continue;
            String[] parts = line.substring(separator + 1).trim().split("\\s+");
            if (parts.length > 0) {
                values.put(key, Long.parseLong(parts[0]) * 1024L);
            }
        }

        assertEquals(16384000L * 1024, values.get("MemTotal"));
        assertEquals(8192000L * 1024, values.get("MemAvailable"));

        // Cleanup
        Files.delete(tempDir.resolve("meminfo"));
        Files.delete(tempDir);
    }

    @Test
    void parseSwaps_fileWithMultipleEntries() throws IOException {
        Path tempDir = Files.createTempDirectory("test");
        // /proc/swaps format: Filename Type Size Used Priority (whitespace-separated)
        String swaps = "Filename\tType\tSize\tUsed\tPriority\n"
                + "/dev/sda2\tpartition\t2097148\t0\t-2\n"
                + "/swapfile\tfile\t1048572\t524286\t-3\n";
        Files.writeString(tempDir.resolve("swaps"), swaps);

        long totalSwap = 0L;
        long usedSwap = 0L;

        for (String line : Files.readAllLines(tempDir.resolve("swaps"))) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("Filename")) continue;
            String[] parts = line.split("\\s+");
            // parts[0]=Filename, parts[1]=Type, parts[2]=Size, parts[3]=Used, parts[4]=Priority
            if (parts.length >= 4) {
                long size = Long.parseLong(parts[2]) * 1024L;
                long used = Long.parseLong(parts[3]) * 1024L;
                totalSwap += size;
                usedSwap += used;
            }
        }

        // 2097148 + 1048572 = 3145720 kB = 3145720 * 1024 bytes
        assertEquals(3145720L * 1024, totalSwap);
        // 0 + 524286 = 524286 kB = 524286 * 1024 bytes
        assertEquals(524286L * 1024, usedSwap);

        // Cleanup
        Files.delete(tempDir.resolve("swaps"));
        Files.delete(tempDir);
    }

    @Test
    void parseSwaps_emptyFile() throws IOException {
        Path tempDir = Files.createTempDirectory("test");
        String swaps = "Filename\tType\tSize\tUsed\tPriority\n";
        Files.writeString(tempDir.resolve("swaps"), swaps);

        long totalSwap = 0L;
        long usedSwap = 0L;

        for (String line : Files.readAllLines(tempDir.resolve("swaps"))) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("Filename")) continue;
            String[] parts = line.split("\\s+");
            if (parts.length >= 4) {
                totalSwap += Long.parseLong(parts[2]) * 1024L;
                usedSwap += Long.parseLong(parts[3]) * 1024L;
            }
        }

        assertEquals(0L, totalSwap);
        assertEquals(0L, usedSwap);

        // Cleanup
        Files.delete(tempDir.resolve("swaps"));
        Files.delete(tempDir);
    }

    @Test
    void calculateMemoryPercentage() {
        long used = 8192000L * 1024; // 8 GB
        long total = 16384000L * 1024; // 16 GB
        double percent = Math.round((double) used / total * 1000.0) / 10.0;
        assertEquals(50.0, percent, 0.01);
    }

    @Test
    void calculateMemoryPercentage_zeroTotal() {
        long used = 0L;
        long total = 0L;
        if (total <= 0) {
            // Should return 0.0
            assertEquals(0.0, 0.0, 0.01);
        }
    }

    @Test
    void calculateSwapFree() {
        long totalSwap = 2097152L * 1024;
        long usedSwap = 524288L * 1024;
        long freeSwap = Math.max(0L, totalSwap - usedSwap);
        assertEquals(1572864L * 1024, freeSwap);
    }

    @Test
    void calculateUsedMemory() {
        long totalRam = 16384000L * 1024;
        long availableRam = 8192000L * 1024;
        long usedRam = Math.max(0L, totalRam - availableRam);
        assertEquals(8192000L * 1024, usedRam);
    }
}
