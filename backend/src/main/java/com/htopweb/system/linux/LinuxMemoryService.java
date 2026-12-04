package com.htopweb.system.linux;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

@Service
public class LinuxMemoryService {

    private static final Path HOST_PROC = com.htopweb.system.HostPaths.PROC;
    private static final java.util.Set<String> MEMINFO_KEYS =
            java.util.Set.of("MemTotal", "MemAvailable", "Buffers", "Cached", "SReclaimable");
    private static final Logger log = LoggerFactory.getLogger(LinuxMemoryService.class);

    public LinuxMemoryService() {
    }

    public LinuxMemoryResponse getDetails() {
        Map<String, Long> meminfo = readHostMeminfo();
        Map<String, Long> swaps = readHostSwaps();

        long totalRam = meminfo.getOrDefault("MemTotal", 0L);
        long availableRam = meminfo.getOrDefault("MemAvailable", 0L);
        long usedRam = Math.max(0L, totalRam - availableRam);

        long totalSwap = swaps.getOrDefault("total", 0L);
        long usedSwap = swaps.getOrDefault("used", 0L);
        long freeSwap = Math.max(0L, totalSwap - usedSwap);

        return new LinuxMemoryResponse(
                totalRam,
                usedRam,
                availableRam,
                percentage(usedRam, totalRam),
                totalSwap,
                usedSwap,
                freeSwap,
                percentage(usedSwap, totalSwap),
                meminfo.getOrDefault("Buffers", 0L) + meminfo.getOrDefault("Cached", 0L)
                        + meminfo.getOrDefault("SReclaimable", 0L)
        );
    }

    private Map<String, Long> readHostMeminfo() {
        Map<String, Long> values = new HashMap<>();
        Path meminfoFile = HOST_PROC.resolve("meminfo");

        try {
            if (!Files.isRegularFile(meminfoFile)) {
                log.warn("Host meminfo is unavailable: {}", meminfoFile);
                return values;
            }

            for (String line : Files.readAllLines(meminfoFile)) {
                int separator = line.indexOf(':');
                if (separator < 0) {
                    continue;
                }

                String key = line.substring(0, separator).trim();
                if (!MEMINFO_KEYS.contains(key)) {
                    continue;
                }

                String[] parts = line.substring(separator + 1).trim().split("\\s+");
                if (parts.length > 0) {
                    // Linux meminfo values are reported in kB.
                    values.put(key, Long.parseLong(parts[0]) * 1024L);
                }
            }
        } catch (IOException | NumberFormatException e) {
            log.warn("Failed to read host meminfo: {}", e.getMessage());
        }

        return values;
    }

    private Map<String, Long> readHostSwaps() {
        Map<String, Long> result = new HashMap<>();
        result.put("total", 0L);
        result.put("used", 0L);

        Path swapsFile = HOST_PROC.resolve("swaps");

        try {
            if (!Files.isRegularFile(swapsFile)) {
                return result;
            }

            long totalSwap = 0L;
            long usedSwap = 0L;

            for (String line : Files.readAllLines(swapsFile)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("Filename")) {
                    continue;
                }

                String[] parts = line.split("\\s+");
                // Format: Filename Type Size Used Priority
                if (parts.length >= 4) {
                    // Size and Used columns are in kB.
                    long size = Long.parseLong(parts[2]) * 1024L;
                    long used = Long.parseLong(parts[3]) * 1024L;
                    totalSwap += size;
                    usedSwap += used;
                }
            }

            result.put("total", totalSwap);
            result.put("used", usedSwap);
        } catch (IOException | NumberFormatException e) {
            log.warn("Failed to read host swaps: {}", e.getMessage());
        }

        return result;
    }

    private double percentage(long used, long total) {
        if (total <= 0) {
            return 0.0;
        }

        return Math.round((double) used / total * 1000.0) / 10.0;
    }
}