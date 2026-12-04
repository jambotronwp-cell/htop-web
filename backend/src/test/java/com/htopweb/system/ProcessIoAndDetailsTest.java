package com.htopweb.system;

import com.htopweb.system.linux.LinuxDetailsService;
import com.htopweb.system.linux.LinuxDiskResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** I/O tab, SHR, kernel and distribution (owner 2026-12-04: htop view without dead buttons, I/O that shows something) */
class ProcessIoAndDetailsTest {

    @TempDir
    Path dir;

    @Test
    void readIo_readAndWriteBytes() throws IOException {
        Path io = dir.resolve("io");
        Files.writeString(io, """
                rchar: 1000
                wchar: 2000
                syscr: 3
                syscw: 4
                read_bytes: 4096
                write_bytes: 8192
                cancelled_write_bytes: 0
                """);
        assertArrayEquals(new long[] {4096, 8192}, SystemProcessesService.readIo(io));
    }

    @Test
    void readIo_unreadableIsNull() {
        assertNull(SystemProcessesService.readIo(dir.resolve("missing")));
    }

    @Test
    void ioRate_firstSampleZeroThenRate() {
        assertNull(SystemProcessesService.ioRate(null, 10L, 1.5));
        assertEquals(0.0, SystemProcessesService.ioRate(100L, null, 1.5));
        assertEquals(1000.0, SystemProcessesService.ioRate(2500L, 1000L, 1.5));
        // counters went back (pid reused): 0, not a negative rate
        assertEquals(0.0, SystemProcessesService.ioRate(10L, 1000L, 1.5));
    }

    @Test
    void readSharedPages_thirdField() throws IOException {
        Path statm = dir.resolve("statm");
        Files.writeString(statm, "1000 200 37 5 0 150 0\n");
        assertEquals(37L, SystemProcessesService.readSharedPages(statm));
        assertEquals(0L, SystemProcessesService.readSharedPages(dir.resolve("none")));
    }

    @Test
    void hostDistribution_prettyNameElseNameElseFallback() throws IOException {
        Path osRelease = dir.resolve("os-release");
        Files.writeString(osRelease, "NAME=\"Debian GNU/Linux\"\nPRETTY_NAME=\"Debian GNU/Linux 13 (trixie)\"\n");
        assertEquals("Debian GNU/Linux 13 (trixie)", invokeDistribution(osRelease, "Ubuntu"));

        Files.writeString(osRelease, "NAME='Alpine Linux'\n");
        assertEquals("Alpine Linux", invokeDistribution(osRelease, "Ubuntu"));

        assertEquals("Ubuntu", invokeDistribution(dir.resolve("none"), "Ubuntu"));
    }

    @Test
    void containerRoot_rootLineOfMounts() throws Exception {
        Path mounts = dir.resolve("mounts");
        Files.writeString(mounts, """
                overlay / overlay ro,relatime,lowerdir=/x 0 0
                proc /proc proc rw 0 0
                /dev/sda1 /etc/hostname ext4 ro 0 0
                """);
        Method method = Class.forName("com.htopweb.system.linux.LinuxDiskService")
                .getDeclaredMethod("containerRoot", Path.class);
        method.setAccessible(true);
        LinuxDiskResponse root = (LinuxDiskResponse) method.invoke(null, mounts);
        assertNotNull(root);
        assertEquals("/", root.mountPoint());
        assertEquals("overlay", root.fileSystem());
        assertTrue(root.totalBytes() > 0);
        assertEquals(root.totalBytes(), root.usedBytes() + root.usableBytes());
    }

    private String invokeDistribution(Path osRelease, String fallback) {
        try {
            Method method = LinuxDetailsService.class.getDeclaredMethod("hostDistribution", Path.class, String.class);
            method.setAccessible(true);
            return (String) method.invoke(null, osRelease, fallback);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
