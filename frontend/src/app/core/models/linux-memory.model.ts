export interface LinuxMemory {
  totalRamBytes: number;
  usedRamBytes: number;
  availableRamBytes: number;
  ramUsagePercent: number;
  totalSwapBytes: number;
  usedSwapBytes: number;
  freeSwapBytes: number;
  swapUsagePercent: number;
  /** Buffers + Cached + SReclaimable */
  buffCacheBytes: number;
}
