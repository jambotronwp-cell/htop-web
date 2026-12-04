package com.htopweb.system;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Where the host is seen from. With the host mounted ({@code /proc:/host/proc:ro}, the usual compose) — the host;
 * without it — the container itself (its processes, its network; CPU and memory of the kernel are the same): so the
 * image runs without host mounts too, as in the public demo (owner 2026-12-03, 99.5).
 */
public final class HostPaths {

    /** /host/proc when the host is mounted, else /proc of the container */
    public static final Path PROC = Files.isDirectory(Path.of("/host/proc")) ? Path.of("/host/proc") : Path.of("/proc");

    private HostPaths() {
    }
}
