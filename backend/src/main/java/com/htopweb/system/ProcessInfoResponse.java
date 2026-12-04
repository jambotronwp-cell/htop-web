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
        String command,
        // As htop: parent (tree view F5), PRI and NI from /proc/<pid>/stat, SHR from statm
        int parentPid,
        long priority,
        long nice,
        long sharedMemoryBytes,
        // I/O tab: disk read and write per second from /proc/<pid>/io (read_bytes, write_bytes, as htop's DISK READ/WRITE);
        // null when the file cannot be read (a process of another user without CAP_SYS_PTRACE: htop shows N/A too)
        Double ioReadBytesPerSecond,
        Double ioWriteBytesPerSecond
) {
}