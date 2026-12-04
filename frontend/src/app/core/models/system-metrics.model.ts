export interface SystemMetrics {
  operatingSystem: string;
  osVersion: string;
  hostname: string;
  processor: string;
  logicalProcessors: number;
  cpuUsagePercent: number;
  totalMemoryBytes: number;
  availableMemoryBytes: number;
  usedMemoryBytes: number;
  memoryUsagePercent: number;
}
