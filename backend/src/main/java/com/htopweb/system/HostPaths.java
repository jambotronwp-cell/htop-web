package com.htopweb.system;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Where the host is seen from. With the host mounted ({@code /proc:/host/proc:ro}, the usual compose) — the host;
 * without it — the container itself (its processes, its network; CPU and memory of the kernel are the same): so the
 * image runs without host mounts too, as in the public demo (owner 2026-12-03, 99.5).
 */
public final class HostPaths {

    /** true — the host is mounted (/host/proc); false — htop-web sees its container (the public demo) */
    public static final boolean HOST = Files.isDirectory(Path.of("/host/proc"));

    /** /host/proc when the host is mounted, else /proc of the container */
    public static final Path PROC = HOST ? Path.of("/host/proc") : Path.of("/proc");

    /** /host/sys when the host is mounted, else /sys of the container */
    public static final Path SYS = HOST ? Path.of("/host/sys") : Path.of("/sys");

    /** The running kernel (uname -r): the same in a container and on the host */
    public static String kernelRelease() {
        try {
            return Files.readString(PROC.resolve("sys/kernel/osrelease")).trim();
        } catch (java.io.IOException | SecurityException e) {
            return "";
        }
    }

    private HostPaths() {
    }
}
