export interface CpuCore {
  core: number;
  usagePercent: number;
}

export interface CpuDetails {
  totalUsagePercent: number;
  logicalProcessors: number;
  cores: CpuCore[];
}
