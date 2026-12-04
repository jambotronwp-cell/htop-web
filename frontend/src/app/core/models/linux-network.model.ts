
export interface LinuxNetwork {
  name: string;
  displayName: string;
  bytesReceived: number;
  bytesSent: number;
  packetsReceived: number;
  packetsSent: number;
  inboundErrors: number;
  outboundErrors: number;
  receiveBytesPerSecond: number;
  sendBytesPerSecond: number;
  receiveMbps: number;
  sendMbps: number;
}

