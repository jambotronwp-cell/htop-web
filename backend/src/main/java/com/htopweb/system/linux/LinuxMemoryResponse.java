package com.htopweb.system.linux;

public record LinuxMemoryResponse(
        long totalRamBytes,
        long usedRamBytes,
        long availableRamBytes,
        double ramUsagePercent,
        long totalSwapBytes,
        long usedSwapBytes,
        long freeSwapBytes,
        double swapUsagePercent,
        // Buffers + Cached + SReclaimable (as free and htop): memory the kernel gives back when needed
        long buffCacheBytes
) {}