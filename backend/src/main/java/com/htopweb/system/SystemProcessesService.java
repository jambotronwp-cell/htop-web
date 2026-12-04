
package com.htopweb.system;

import oshi.SystemInfo;
import oshi.software.os.OSProcess;
import oshi.software.os.OperatingSystem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 99.6: process CPU as htop shows it — measured in the background once per {@link SystemMetricsService#SAMPLE_MILLIS}
 * while someone looks (a request within {@link #ACTIVE_MILLIS}), requests get the last list. Before, every request
 * moved the one previous snapshot, and two tabs made windows of a fraction of a second.
 */
@Service
public class SystemProcessesService {

    static final long ACTIVE_MILLIS = 60_000;

    private static final Logger log =
            LoggerFactory.getLogger(SystemProcessesService.class);

    private static final Path HOST_PROC = Path.of("/host/proc");
    private static final Path PROC = Path.of("/proc");

    private final OperatingSystem _operatingSystem;
    private final int _logicalProcessorCount;
    private final long _clockTicksPerSecond;
    private final long _pageSizeBytes;

    private final AtomicReference<Map<Integer, ProcessSnapshot>> _previousProcesses =
            new AtomicReference<>(new HashMap<>());

    private final AtomicLong _previousSampleNanos = new AtomicLong(System.nanoTime());

    private final AtomicLong _lastRequestMillis = new AtomicLong();
    private volatile List<ProcessInfoResponse> _last;
    private volatile long _lastSampleMillis;
    private final java.util.concurrent.ScheduledExecutorService _sampler =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "process-sampler");
                thread.setDaemon(true);
                return thread;
            });

    public SystemProcessesService() {
        SystemInfo systemInfo = new SystemInfo();
        _operatingSystem = systemInfo.getOperatingSystem();
        _logicalProcessorCount = Math.max(
                1,
                systemInfo.getHardware()
                        .getProcessor()
                        .getLogicalProcessorCount()
        );

        _clockTicksPerSecond = readPositiveSystemValue(
                "getconf CLK_TCK", 100L
        );
        _pageSizeBytes = readPositiveSystemValue(
                "getconf PAGESIZE", 4096L
        );
        _sampler.scheduleAtFixedRate(this::sampleWhileWatched, SystemMetricsService.SAMPLE_MILLIS,
                SystemMetricsService.SAMPLE_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    @jakarta.annotation.PreDestroy
    void stop() {
        _sampler.shutdownNow();
    }

    public List<ProcessInfoResponse> getProcesses() {
        long now = System.currentTimeMillis();
        _lastRequestMillis.set(now);
        List<ProcessInfoResponse> last = _last;
        // The sampler is on and fresh — its list; after a pause — a sample now (CPU 0 as htop's first frame,
        // then the sampler keeps 1.5 s windows)
        if (last != null && now - _lastSampleMillis <= 2 * SystemMetricsService.SAMPLE_MILLIS) {
            return last;
        }
        return sample();
    }

    private void sampleWhileWatched() {
        if (System.currentTimeMillis() - _lastRequestMillis.get() > ACTIVE_MILLIS) {
            _last = null;
            return;
        }
        try {
            sample();
        } catch (RuntimeException e) {
            log.debug("Process sample failed: {}", e.getMessage());
        }
    }

    synchronized List<ProcessInfoResponse> sample() {
        List<ProcessInfoResponse> result = scan();
        _last = result;
        _lastSampleMillis = System.currentTimeMillis();
        return result;
    }

    private List<ProcessInfoResponse> scan() {
        Path procRoot = Files.isDirectory(HOST_PROC) ? HOST_PROC : PROC;

        if (!Files.isReadable(procRoot)) {
            log.warn("Process information is unavailable: {}", procRoot);
            return getProcessesFromOshi();
        }

        long nowNanos = System.nanoTime();
        long prevNanos = _previousSampleNanos.getAndSet(nowNanos);
        double elapsedSeconds =
                (nowNanos - prevNanos) / 1_000_000_000.0;

        long bootTimeSeconds = readBootTime(procRoot);
        Map<Integer, ProcessSnapshot> currentProcesses = new HashMap<>();
        List<ProcessInfoResponse> result = new ArrayList<>();

        // After a pause the old snapshot would give an average over minutes — then 0, as htop's first frame
        Map<Integer, ProcessSnapshot> previousMap = elapsedSeconds > 10 ? Map.of() : _previousProcesses.get();
        Map<String, String> users = readUsers();
        try (var entries = Files.list(procRoot)) {
            entries.filter(path ->
                            path.getFileName().toString().matches("\\d+"))
                    .forEach(path -> {
                        try {
                            int pid = Integer.parseInt(
                                    path.getFileName().toString()
                            );

                            ProcessSnapshot current = readProcess(
                                    path, pid, bootTimeSeconds
                            );

                            if (current == null) {
                                return;
                            }

                            currentProcesses.put(pid, current);

                            ProcessSnapshot previous = previousMap.get(pid);

                            double cpuUsage = 0.0;

                            if (previous != null
                                    && previous.startTimeTicks()
                                    == current.startTimeTicks()
                                    && elapsedSeconds > 0.0) {
                                long deltaTicks =
                                        current.cpuTicks() - previous.cpuTicks();

                                if (deltaTicks >= 0) {
                                    // As in top and htop: 100% = one core fully busy (a process may use several)
                                    cpuUsage = deltaTicks
                                            / (double) _clockTicksPerSecond
                                            / elapsedSeconds
                                            * 100.0;
                                }
                            }

                            cpuUsage = Math.max(
                                    0.0, Math.min(100.0 * _logicalProcessorCount, cpuUsage)
                            );

                            boolean sameProcess = previous != null
                                    && previous.startTimeTicks() == current.startTimeTicks();
                            Double ioRead = ioRate(current.ioReadBytes(),
                                    sameProcess ? previous.ioReadBytes() : null, elapsedSeconds);
                            Double ioWrite = ioRate(current.ioWriteBytes(),
                                    sameProcess ? previous.ioWriteBytes() : null, elapsedSeconds);

                            result.add(new ProcessInfoResponse(
                                    pid,
                                    current.name(),
                                    current.state(),
                                    Math.round(cpuUsage * 10.0) / 10.0,
                                    current.residentMemoryBytes(),
                                    current.virtualMemoryBytes(),
                                    current.uptimeSeconds(),
                                    current.threadCount(),
                                    users.getOrDefault(current.uid(), current.uid()),
                                    current.command(),
                                    current.parentPid(),
                                    current.priority(),
                                    current.nice(),
                                    current.sharedMemoryBytes(),
                                    ioRead,
                                    ioWrite
                            ));
                        } catch (IOException | NumberFormatException
                                 | SecurityException e) {
                            log.debug("Process {} became inaccessible: {}", path.getFileName(), e.getMessage());
                        }
                    });
        } catch (IOException e) {
            log.warn("Cannot read process list from {}: {}",
                    procRoot, e.getMessage());
            return getProcessesFromOshi();
        }

        _previousProcesses.set(currentProcesses);

        result.sort(Comparator.comparingDouble(
                ProcessInfoResponse::cpuUsagePercent
        ).reversed());

        return result;
    }

    private ProcessSnapshot readProcess(
            Path processPath,
            int pid,
            long bootTimeSeconds
    ) throws IOException {
        String stat = Files.readString(processPath.resolve("stat")).trim();

        int open = stat.indexOf('(');
        int close = stat.lastIndexOf(')');

        if (open < 0 || close <= open) {
            return null;
        }

        String name = stat.substring(open + 1, close);
        String[] fields = stat.substring(close + 2).trim().split("\\s+");

        // Array begins at Linux stat field 3 (state).
        if (fields.length < 22) {
            return null;
        }

        String state = fields[0];
        long userTicks = Long.parseLong(fields[11]); // field 14
        long systemTicks = Long.parseLong(fields[12]); // field 15
        long startTicks = Long.parseLong(fields[19]); // field 22
        long virtualBytes = Long.parseLong(fields[20]); // field 23
        long residentPages = Long.parseLong(fields[21]); // field 24
        int parentPid = Integer.parseInt(fields[1]); // field 4
        long priority = Long.parseLong(fields[15]); // field 18
        long nice = Long.parseLong(fields[16]); // field 19
        long sharedBytes = readSharedPages(processPath.resolve("statm")) * _pageSizeBytes;
        long[] io = readIo(processPath.resolve("io"));

        String[] status = readStatus(processPath.resolve("status"));
        int threadCount = Integer.parseInt(status[0]);
        String uid = status[1];
        String command = readCommand(processPath.resolve("cmdline"), name);

        long uptimeSeconds = 0L;

        if (bootTimeSeconds > 0L) {
            long processStartSeconds = bootTimeSeconds
                    + startTicks / _clockTicksPerSecond;
            uptimeSeconds = Math.max(
                    0L, System.currentTimeMillis() / 1000L
                            - processStartSeconds
            );
        }

        return new ProcessSnapshot(
                pid,
                name,
                state,
                userTicks + systemTicks,
                startTicks,
                Math.max(0L, virtualBytes),
                Math.max(0L, residentPages) * _pageSizeBytes,
                uptimeSeconds,
                threadCount,
                uid,
                command,
                parentPid,
                priority,
                nice,
                Math.max(0L, sharedBytes),
                io == null ? null : io[0],
                io == null ? null : io[1]
        );
    }

    // Bytes per second between two samples; null — unreadable now; 0 — first sample of this process (as htop)
    static Double ioRate(Long current, Long previous, double elapsedSeconds) {
        if (current == null) {
            return null;
        }
        if (previous == null || elapsedSeconds <= 0.0 || current < previous) {
            return 0.0;
        }
        return Math.round((current - previous) / elapsedSeconds * 10.0) / 10.0;
    }

    // /proc/<pid>/io: {read_bytes, write_bytes} (the storage layer, as htop's DISK READ/WRITE); null if not readable
    static long[] readIo(Path ioFile) {
        try {
            long read = -1;
            long write = -1;
            for (String line : Files.readAllLines(ioFile)) {
                if (line.startsWith("read_bytes:")) {
                    read = Long.parseLong(line.substring("read_bytes:".length()).trim());
                } else if (line.startsWith("write_bytes:")) {
                    write = Long.parseLong(line.substring("write_bytes:".length()).trim());
                }
            }
            return read < 0 || write < 0 ? null : new long[] {read, write};
        } catch (IOException | SecurityException | NumberFormatException e) {
            return null;
        }
    }

    // /proc/<pid>/statm, third field: resident shared pages (htop's SHR)
    static long readSharedPages(Path statmFile) {
        try {
            String[] fields = Files.readString(statmFile).trim().split("\\s+");
            return fields.length > 2 ? Long.parseLong(fields[2]) : 0L;
        } catch (IOException | SecurityException | NumberFormatException e) {
            return 0L;
        }
    }

    // Threads and the real uid from /proc/<pid>/status: {threads, uid}
    private String[] readStatus(Path statusFile) {
        String threads = "0";
        String uid = "?";
        try {
            for (String line : Files.readAllLines(statusFile)) {
                if (line.startsWith("Threads:")) {
                    threads = String.valueOf(Integer.parseInt(line.substring("Threads:".length()).trim()));
                } else if (line.startsWith("Uid:")) {
                    String[] ids = line.substring("Uid:".length()).trim().split("\\s+");
                    if (ids.length > 0) {
                        uid = ids[0];
                    }
                }
            }
        } catch (IOException | NumberFormatException e) {
            log.debug("Failed to read process status: {}", e.getMessage());
        }
        return new String[] {threads, uid};
    }

    static final int COMMAND_MAX_LENGTH = 512;

    // /proc/<pid>/cmdline: arguments separated by NUL; empty for kernel threads -> [name], as ps shows them
    static String readCommand(Path cmdlineFile, String name) {
        try {
            byte[] raw = Files.readAllBytes(cmdlineFile);
            String command = new String(raw, java.nio.charset.StandardCharsets.UTF_8).replace('\0', ' ').trim();
            if (command.isEmpty()) {
                return "[" + name + "]";
            }
            return command.length() > COMMAND_MAX_LENGTH ? command.substring(0, COMMAND_MAX_LENGTH) + "…" : command;
        } catch (IOException | SecurityException e) {
            return "[" + name + "]";
        }
    }

    private static final Path HOST_PASSWD = Path.of("/host/etc/passwd");

    // uid -> user name of the host (/host/etc/passwd); without the file the uid is shown
    static Map<String, String> readUsers(Path passwd) {
        Map<String, String> users = new HashMap<>();
        try {
            for (String line : Files.readAllLines(passwd)) {
                String[] fields = line.split(":", -1);
                if (fields.length > 2 && !fields[0].isEmpty()) {
                    users.putIfAbsent(fields[2], fields[0]);
                }
            }
        } catch (IOException | SecurityException e) {
            log.debug("Host users are unavailable: {}", e.getMessage());
        }
        return users;
    }

    private Map<String, String> readUsers() {
        return readUsers(HOST_PASSWD);
    }

    private long readBootTime(Path procRoot) {
        try {
            for (String line : Files.readAllLines(procRoot.resolve("stat"))) {
                if (line.startsWith("btime ")) {
                    return Long.parseLong(line.substring(6).trim());
                }
            }
        } catch (IOException | NumberFormatException e) {
            log.debug("Failed to read boot time: {}", e.getMessage());
        }

        return 0L;
    }

    private long readPositiveSystemValue(String command, long fallback) {
        try {
            Process process = new ProcessBuilder(
                    "/bin/sh", "-c", command
            ).redirectErrorStream(true).start();

            String output = new String(
                    process.getInputStream().readAllBytes()
            ).trim();

            if (process.waitFor() == 0) {
                long value = Long.parseLong(output);

                if (value > 0L) {
                    return value;
                }
            }
        } catch (Exception e) {
            log.debug("Cannot read system value for {}: {}", command,
                    e.getMessage());
        }

        return fallback;
    }

    private List<ProcessInfoResponse> getProcessesFromOshi() {
        return _operatingSystem.getProcesses().stream()
                .map(process -> new ProcessInfoResponse(
                        process.getProcessID(),
                        process.getName(),
                        process.getState().name(),
                        0.0,
                        process.getResidentMemory(),
                        process.getVirtualSize(),
                        Math.max(0L, (System.currentTimeMillis()
                                - process.getStartTime()) / 1000L),
                        process.getThreadCount(),
                        process.getUser(),
                        process.getCommandLine().isBlank() ? "[" + process.getName() + "]" : process.getCommandLine(),
                        process.getParentProcessID(),
                        process.getPriority(),
                        0L,
                        0L,
                        null,
                        null
                ))
                .sorted(Comparator.comparingLong(
                        ProcessInfoResponse::residentMemoryBytes
                ).reversed())
                .toList();
    }

    private record ProcessSnapshot(
            int pid,
            String name,
            String state,
            long cpuTicks,
            long startTimeTicks,
            long virtualMemoryBytes,
            long residentMemoryBytes,
            long uptimeSeconds,
            int threadCount,
            String uid,
            String command,
            int parentPid,
            long priority,
            long nice,
            long sharedMemoryBytes,
            Long ioReadBytes,
            Long ioWriteBytes
    ) {
    }
}
