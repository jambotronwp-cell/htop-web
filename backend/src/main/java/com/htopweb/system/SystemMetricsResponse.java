package com.htopweb.system;

public record SystemMetricsResponse(
        String operatingSystem,
        String osVersion,
        String hostname,
        String processor,
        int logicalProcessors,
        double cpuUsagePercent,
        long totalMemoryBytes,
        long availableMemoryBytes,
        long usedMemoryBytes,
        double memoryUsagePercent
) {
}