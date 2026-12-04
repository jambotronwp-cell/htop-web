
package com.htopweb.system.linux;

public record LinuxNetworkResponse(
        String name,
        String displayName,
        long bytesReceived,
        long bytesSent,
        long packetsReceived,
        long packetsSent,
        long inboundErrors,
        long outboundErrors,
        double receiveBytesPerSecond,
        double sendBytesPerSecond,
        double receiveMbps,
        double sendMbps
) {}
