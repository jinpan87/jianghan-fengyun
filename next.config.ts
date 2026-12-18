import type { NextConfig } from 'next';

const nextConfig: NextConfig = {
  // Electron 离线包需要静态导出目录
  ...(process.env.ELECTRON_EXPORT === '1' ? { output: 'export' as const } : {}),
};

export default nextConfig;
