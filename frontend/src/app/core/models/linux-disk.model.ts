export interface LinuxDisk {
  name: string;
  mountPoint: string;
  fileSystem: string;
  totalBytes: number;
  usableBytes: number;
  usedBytes: number;
  usagePercent: number;
}
