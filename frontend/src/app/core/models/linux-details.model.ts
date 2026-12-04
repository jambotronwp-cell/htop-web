export interface LinuxDetails {
  linux: boolean;
  hostname: string;
  distribution: string;
  kernelVersion: string;
  uptimeSeconds: number;
  loadAverage1Min: number;
  loadAverage5Min: number;
  loadAverage15Min: number;
  logicalProcessors: number;
}
