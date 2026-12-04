package com.htopweb.system.linux;

public record LinuxDiskResponse(
        String name,
        String mountPoint,
        String fileSystem,
        long totalBytes,
        long usableBytes,
        long usedBytes,
        double usagePercent
) {}