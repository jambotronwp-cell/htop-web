export interface SystemProcess {
  pid: number;
  name: string;
  state: string;
  cpuUsagePercent: number;
  residentMemoryBytes: number;
  virtualMemoryBytes: number;
  uptimeSeconds: number;
  threadCount: number;
  /** Owner: user name on the host, or the uid */
  user: string;
  /** Full command line; [name] for kernel threads */
  command: string;
}
