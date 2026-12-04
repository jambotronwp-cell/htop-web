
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
        String distribution = _operatingSystem.getFamily();
        String kernelVersion = _operatingSystem.getVersionInfo().getVersion();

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

    private double safeLoad(double[] values, int index) {
        if (values == null || values.length <= index
                || !Double.isFinite(values[index])
                || values[index] < 0) {
            return -1.0;
        }

        return Math.round(values[index] * 100.0) / 100.0;
    }
}
