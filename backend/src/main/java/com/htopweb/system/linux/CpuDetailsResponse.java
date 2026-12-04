package com.htopweb.system.linux;

import java.util.List;

public record CpuDetailsResponse(
        double totalUsagePercent,
        int logicalProcessors,
        List<CpuCoreResponse> cores
) {
    public record CpuCoreResponse(
            int core,
            double usagePercent
    ) {}
}