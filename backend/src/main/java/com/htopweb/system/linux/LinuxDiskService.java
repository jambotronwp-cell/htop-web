
package com.htopweb.system.linux;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class LinuxDiskService {

    private static final Logger log =
            LoggerFactory.getLogger(LinuxDiskService.class);

    private static final Path HOST_PROC = com.htopweb.system.HostPaths.PROC;
    private static final Path HOST_ROOT = Path.of("/host");
    private static final Path HOST_MOUNTS =
            HOST_PROC.resolve("1/mounts");

    private static final Set<String> EXCLUDED_TYPES = Set.of(
            "proc", "sysfs", "devtmpfs", "devpts", "tmpfs",
            "cgroup", "cgroup2", "overlay", "squashfs",
            "tracefs", "securityfs", "debugfs", "pstore",
            "configfs", "fusectl", "mqueue", "hugetlbfs",
            "rpc_pipefs", "autofs"
    );

    public List<LinuxDiskResponse> getDisks() {
        // Without the host (the demo): the root file system of the container, so the I/O tab is not empty
        if (!com.htopweb.system.HostPaths.HOST) {
            LinuxDiskResponse root = containerRoot(HOST_MOUNTS);
            return root == null ? List.of() : List.of(root);
        }

        if (!Files.isReadable(HOST_MOUNTS)) {
            log.error("Host mounts file is not readable: {}", HOST_MOUNTS);
            return List.of();
        }

        try {
            List<LinuxDiskResponse> disks = Files.readAllLines(HOST_MOUNTS)
                    .stream()
                    .map(line -> line.trim().split("\\s+"))
                    .filter(fields -> fields.length >= 3)
                    .filter(fields -> fields[0].startsWith("/dev/"))
                    .filter(fields -> !EXCLUDED_TYPES.contains(fields[2]))
                    .map(this::toHostResponse)
                    .filter(Objects::nonNull)
                    .collect(java.util.stream.Collectors.toMap(
                            LinuxDiskResponse::mountPoint,
                            disk -> disk,
                            (first, second) -> first
                    ))
                    .values()
                    .stream()
                    .sorted(Comparator.comparing(
                            LinuxDiskResponse::mountPoint
                    ))
                    .toList();

            log.debug("Found {} host disks", disks.size());
            return disks;
        } catch (IOException e) {
            log.error("Failed to read host mounts: {}", e.getMessage(), e);
            return List.of();
        }
    }

    private LinuxDiskResponse toHostResponse(String[] fields) {
        String device = unescapeMountField(fields[0]);
        String hostMount = unescapeMountField(fields[1]);
        String type = fields[2];

        Path accessiblePath = accessiblePath(hostMount);

        if (accessiblePath == null) {
            // Mounts that are not bind-mounted into the container (/boot, /boot/efi, …) are skipped
            log.debug("Host mount path is unavailable: {}", hostMount);
            return null;
        }

        try {
            FileStore store = Files.getFileStore(accessiblePath);

            long total = Math.max(0L, store.getTotalSpace());
            long usable = Math.max(
                    0L,
                    Math.min(total, store.getUsableSpace())
            );

            if (total == 0L) {
                log.warn("Host disk has zero capacity: {}", hostMount);
                return null;
            }

            long used = total - usable;
            double usage = Math.round(
                    (double) used / total * 1000.0
            ) / 10.0;

            return new LinuxDiskResponse(
                    device,
                    hostMount,
                    type,
                    total,
                    usable,
                    used,
                    usage
            );
        } catch (IOException | SecurityException e) {
            log.warn(
                    "Cannot read capacity for host mount {}: {}",
                    hostMount,
                    e.getMessage()
            );
            return null;
        }
    }

    // The host root itself is not mounted at /host: its size comes from a file of the root file system
    // that is bind-mounted (/host/root if mounted as a whole, else /host/etc/hostname)
    static final List<Path> ROOT_CANDIDATES = List.of(HOST_ROOT.resolve("root"), HOST_ROOT.resolve("etc/hostname"));

    static Path accessiblePath(String hostMount) {
        if ("/".equals(hostMount)) {
            return ROOT_CANDIDATES.stream().filter(Files::exists).findFirst().orElse(null);
        }
        Path path = HOST_ROOT.resolve(hostMount.startsWith("/") ? hostMount.substring(1) : hostMount).normalize();
        if (!path.startsWith(HOST_ROOT) || path.equals(HOST_ROOT) || !Files.exists(path)) {
            return null;
        }
        return path;
    }

    // The "/" line of the container's mounts (overlay as a rule) with the size of its file system
    static LinuxDiskResponse containerRoot(Path mounts) {
        String device = "overlay";
        String type = "overlay";
        try {
            for (String line : Files.readAllLines(mounts)) {
                String[] fields = line.trim().split("\\s+");
                if (fields.length >= 3 && "/".equals(fields[1])) {
                    device = fields[0];
                    type = fields[2];
                }
            }
            FileStore store = Files.getFileStore(Path.of("/"));
            long total = Math.max(0L, store.getTotalSpace());
            if (total == 0L) {
                return null;
            }
            long usable = Math.max(0L, Math.min(total, store.getUsableSpace()));
            long used = total - usable;
            return new LinuxDiskResponse(device, "/", type, total, usable, used,
                    Math.round((double) used / total * 1000.0) / 10.0);
        } catch (IOException | SecurityException e) {
            log.warn("Cannot read the container root: {}", e.getMessage());
            return null;
        }
    }

    private String unescapeMountField(String value) {
        return value.replace("\\040", " ")
                .replace("\\011", "\t")
                .replace("\\012", "\n")
                .replace("\\134", "\\");
    }
}
