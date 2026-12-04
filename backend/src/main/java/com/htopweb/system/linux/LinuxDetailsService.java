
package com.htopweb.system.linux;

import oshi.SystemInfo;
import oshi.software.os.OperatingSystem;

import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class LinuxDetailsService {

    private final OperatingSystem _operatingSystem;
    private final int _logicalProcessors;

    private final oshi.hardware.CentralProcessor _processor;

    public LinuxDetailsService() {
        SystemInfo systemInfo = new SystemInfo();

        _operatingSystem = systemInfo.getOperatingSystem();
        _logicalProcessors = systemInfo.getHardware()
                .getProcessor()
                .getLogicalProcessorCount();
        _processor = systemInfo.getHardware().getProcessor();
    }

    public LinuxDetailsResponse getDetails() {
        boolean linux = System.getProperty("os.name", "")
                .toLowerCase(Locale.ROOT)
                .contains("linux");

        String hostname = _operatingSystem.getNetworkParams().getHostName();
        // Kernel = uname -r (OSHI gave the distribution version here, "26.04.1 LTS"); distribution without the host
        // mounted is the image's — marked "(container)"
        String distribution = com.htopweb.system.HostPaths.HOST
                ? hostDistribution(java.nio.file.Path.of("/host/etc/os-release"), _operatingSystem.getFamily())
                : _operatingSystem.getFamily() + " (container)";
        String kernelVersion = com.htopweb.system.HostPaths.kernelRelease();
        if (kernelVersion.isBlank()) {
            kernelVersion = _operatingSystem.getVersionInfo().getVersion();
        }

        long uptimeSeconds = _operatingSystem.getSystemUptime();

        double[] loadAverages = _processor.getSystemLoadAverage(3);

        return new LinuxDetailsResponse(
                linux,
                hostname,
                distribution,
                kernelVersion,
                uptimeSeconds,
                safeLoad(loadAverages, 0),
                safeLoad(loadAverages, 1),
                safeLoad(loadAverages, 2),
                _logicalProcessors
        );
    }

    // PRETTY_NAME (else NAME) of the host's os-release; OSHI alone reads the image's file
    static String hostDistribution(java.nio.file.Path osRelease, String fallback) {
        String name = null;
        try {
            for (String line : java.nio.file.Files.readAllLines(osRelease)) {
                if (line.startsWith("PRETTY_NAME=")) {
                    return unquote(line.substring("PRETTY_NAME=".length()));
                }
                if (line.startsWith("NAME=")) {
                    name = unquote(line.substring("NAME=".length()));
                }
            }
        } catch (java.io.IOException | SecurityException e) {
            return fallback;
        }
        return name == null || name.isBlank() ? fallback : name;
    }

    private static String unquote(String value) {
        String v = value.trim();
        if (v.length() >= 2 && (v.startsWith("\"") && v.endsWith("\"") || v.startsWith("'") && v.endsWith("'"))) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }

    private double safeLoad(double[] values, int index) {
        if (values == null || values.length <= index
                || !Double.isFinite(values[index])
                || values[index] < 0) {
            return -1.0;
        }

        return Math.round(values[index] * 100.0) / 100.0;
    }
}
