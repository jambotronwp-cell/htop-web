
package com.htopweb.system.linux;

public record LinuxDetailsResponse(
        boolean linux,
        String hostname,
        String distribution,
        String kernelVersion,
        long uptimeSeconds,
        double loadAverage1Min,
        double loadAverage5Min,
        double loadAverage15Min,
        int logicalProcessors
) {
}
