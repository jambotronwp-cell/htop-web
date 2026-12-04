
package com.htopweb.system.linux;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Stream;

@Service
public class LinuxNetworkService {

    private static final Logger log =
            LoggerFactory.getLogger(LinuxNetworkService.class);

    private static final Path HOST_PROC = com.htopweb.system.HostPaths.PROC;
    private static final Path HOST_SYS = com.htopweb.system.HostPaths.SYS;

    private static final Path HOST_NET_DEV =
            HOST_PROC.resolve("1/net/dev");

    private static final Path HOST_NET_CLASS =
            HOST_SYS.resolve("class/net");

    private static final Set<String> EXCLUDED_INTERFACES =
            Set.of("lo", "docker0");

    private final ConcurrentMap<String, NetworkSnapshot> _previousSnapshots =
            new ConcurrentHashMap<>();

    public List<LinuxNetworkResponse> getInterfaces() {
        if (!Files.isReadable(HOST_NET_DEV)) {
            log.error("Host network counters unavailable: {}", HOST_NET_DEV);
            return List.of();
        }

        try {
            List<LinuxNetworkResponse> result = new ArrayList<>();

            for (String line : Files.readAllLines(HOST_NET_DEV)) {
                int separator = line.indexOf(':');

                if (separator < 0) {
                    continue;
                }

                String name = line.substring(0, separator).trim();

                if (name.isBlank() || !shouldIncludeInterface(name)) {
                    continue;
                }

                String[] values = line.substring(separator + 1)
                        .trim()
                        .split("\\s+");

                if (values.length < 16) {
                    continue;
                }

                result.add(toResponse(
                        name,
                        parseCounter(values[0]),
                        parseCounter(values[1]),
                        parseCounter(values[2]),
                        parseCounter(values[8]),
                        parseCounter(values[9]),
                        parseCounter(values[10])
                ));
            }

            return result;
        } catch (IOException | NumberFormatException e) {
            log.error("Failed to read host network counters: {}",
                    e.getMessage(), e);
            return List.of();
        }
    }

    private boolean shouldIncludeInterface(String name) {
        if (EXCLUDED_INTERFACES.contains(name)
                || name.startsWith("veth")
                || name.startsWith("br-")
                || name.startsWith("docker")) {
            return false;
        }

        // Without the host (the demo) the container has only its own interfaces (eth0, a veth end): all of them count
        if (!com.htopweb.system.HostPaths.HOST) {
            return true;
        }

        Path interfacePath = HOST_NET_CLASS.resolve(name);

        // Physical network interfaces normally expose a "device" symlink.
        if (Files.exists(interfacePath.resolve("device"))) {
            return true;
        }

        // Keep useful virtual interfaces such as WireGuard and tunnels.
        return Files.exists(interfacePath.resolve("wireless"))
                || Files.exists(interfacePath.resolve("tun_flags"))
                || name.startsWith("wg")
                || name.startsWith("tun")
                || name.startsWith("tap")
                || name.startsWith("bond")
                || name.startsWith("br");
    }

    private LinuxNetworkResponse toResponse(
            String name,
            long received,
            long packetsReceived,
            long inboundErrors,
            long sent,
            long packetsSent,
            long outboundErrors
    ) {
        long now = System.nanoTime();

        NetworkSnapshot current =
                new NetworkSnapshot(received, sent, now);

        NetworkSnapshot previous =
                _previousSnapshots.put(name, current);

        double receiveBytesPerSecond = 0.0;
        double sendBytesPerSecond = 0.0;

        if (previous != null && now > previous.timestampNanos()) {
            double elapsed =
                    (now - previous.timestampNanos()) / 1_000_000_000.0;

            if (received >= previous.bytesReceived()) {
                receiveBytesPerSecond =
                        (received - previous.bytesReceived()) / elapsed;
            }

            if (sent >= previous.bytesSent()) {
                sendBytesPerSecond =
                        (sent - previous.bytesSent()) / elapsed;
            }
        }

        Path interfacePath = HOST_NET_CLASS.resolve(name);
        String alias = readFirstLine(interfacePath.resolve("ifalias"));
        String displayName = alias.isBlank() ? name : alias;

        return new LinuxNetworkResponse(
                name,
                displayName,
                received,
                sent,
                packetsReceived,
                packetsSent,
                inboundErrors,
                outboundErrors,
                roundOne(receiveBytesPerSecond),
                roundOne(sendBytesPerSecond),
                roundOne(receiveBytesPerSecond * 8.0 / 1_000_000.0),
                roundOne(sendBytesPerSecond * 8.0 / 1_000_000.0)
        );
    }

    private long parseCounter(String value) {
        return Math.max(0L, Long.parseLong(value));
    }

    private String readFirstLine(Path path) {
        if (!Files.isReadable(path)) {
            return "";
        }

        try (Stream<String> lines = Files.lines(path)) {
            return lines.findFirst().orElse("").trim();
        } catch (IOException e) {
            log.debug("Cannot read {}: {}", path, e.getMessage());
            return "";
        }
    }

    private double roundOne(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private record NetworkSnapshot(
            long bytesReceived,
            long bytesSent,
            long timestampNanos
    ) {}
}
