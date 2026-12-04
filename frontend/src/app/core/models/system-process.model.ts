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
  /** Parent pid: the tree (F5) */
  parentPid: number;
  /** PRI and NI as htop shows them */
  priority: number;
  nice: number;
  /** SHR: resident shared memory */
  sharedMemoryBytes: number;
  /** I/O tab: disk read/write per second; null when the process cannot be read (another user) */
  ioReadBytesPerSecond: number | null;
  ioWriteBytesPerSecond: number | null;
}
