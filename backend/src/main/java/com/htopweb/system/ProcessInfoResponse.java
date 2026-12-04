package com.htopweb.system;

public record ProcessInfoResponse(
        int pid,
        String name,
        String state,
        double cpuUsagePercent,
        long residentMemoryBytes,
        long virtualMemoryBytes,
        long uptimeSeconds,
        int threadCount,
        // Owner (user name from /host/etc/passwd, else the uid) and the full command line ([name] for kernel threads)
        String user,
        String command
) {
}