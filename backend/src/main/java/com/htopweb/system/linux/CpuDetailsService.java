package com.htopweb.system.linux;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class CpuDetailsService {

    private static final Path HOST_PROC = com.htopweb.system.HostPaths.PROC;
    private static final Logger log = LoggerFactory.getLogger(CpuDetailsService.class);

    private static final String CPU_LINE_PREFIX = "cpu";

    private final AtomicReference<CpuTicks[]> _previousCoreTicks = new AtomicReference<>();

    public CpuDetailsService() {
        _previousCoreTicks.set(readHostCpuTicks());
    }

    public CpuDetailsResponse getDetails() {
        CpuTicks[] currentTicks = readHostCpuTicks();
        CpuTicks[] previousTicks = _previousCoreTicks.getAndSet(currentTicks);

        List<CpuDetailsResponse.CpuCoreResponse> cores = new ArrayList<>();

        if (previousTicks == null || currentTicks == null) {
            // First call — return zeros.
            if (currentTicks != null) {
                for (int i = 0; i < currentTicks.length; i++) {
                    cores.add(new CpuDetailsResponse.CpuCoreResponse(i, 0.0));
                }
            }
            return new CpuDetailsResponse(0.0, cores.size(), List.copyOf(cores));
        }

        double totalUsage = 0.0;
        int coreCount = Math.min(previousTicks.length, currentTicks.length);

        for (int i = 0; i < coreCount; i++) {
            CpuTicks curr = currentTicks[i];
            CpuTicks prev = previousTicks[i];

            long totalDelta = curr.total() - prev.total();
            long idleDelta = curr.idle() - prev.idle();

            double usage = 0.0;
            if (totalDelta > 0 && idleDelta >= 0 && idleDelta <= totalDelta) {
                usage = (double) (totalDelta - idleDelta) / totalDelta * 100.0;
            }

            totalUsage += usage;
            cores.add(new CpuDetailsResponse.CpuCoreResponse(i, toPercent(usage)));
        }

        double avgTotal = coreCount > 0 ? totalUsage / coreCount : 0.0;

        return new CpuDetailsResponse(
                toPercent(avgTotal),
                coreCount,
                List.copyOf(cores)
        );
    }

    private CpuTicks[] readHostCpuTicks() {
        Path statFile = HOST_PROC.resolve("stat");

        try {
            if (!Files.isRegularFile(statFile) || !Files.isReadable(statFile)) {
                log.warn("Host CPU statistics are unavailable: {}", statFile);
                return new CpuTicks[0];
            }

            return parseCoreTicks(Files.readAllLines(statFile));
        } catch (IOException | NumberFormatException e) {
            log.warn("Failed to read host CPU statistics: {}", e.getMessage());
            return new CpuTicks[0];
        }
    }

    // Lines of /proc/stat -> ticks of each core (cpu0, cpu1, ...); the aggregate "cpu" line is skipped
    static CpuTicks[] parseCoreTicks(List<String> lines) {
            List<CpuTicks> ticksList = new ArrayList<>();

            for (String line : lines) {
                // Match cpu0, cpu1, etc. (not the aggregate "cpu " line).
                if (!line.startsWith(CPU_LINE_PREFIX)) {
                    continue;
                }

                String[] fields = line.trim().split("\\s+");
                // Skip aggregate "cpu" line (no digit after "cpu").
                if (fields.length < 2 || fields[0].length() < 4 || !Character.isDigit(fields[0].charAt(3))) {
                    continue;
                }

                if (fields.length < 5) {
                    continue;
                }

                long total = 0L;
                for (int i = 1; i < fields.length; i++) {
                    total += Long.parseLong(fields[i]);
                }

                long idle = Long.parseLong(fields[4]);
                if (fields.length > 5) {
                    idle += Long.parseLong(fields[5]); // iowait
                }

                ticksList.add(new CpuTicks(total, idle));
            }

            return ticksList.toArray(new CpuTicks[0]);
    }

    private double toPercent(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }

        return Math.round(
                Math.max(0.0, Math.min(100.0, value)) * 10.0
        ) / 10.0;
    }

    record CpuTicks(long total, long idle) {
    }
}