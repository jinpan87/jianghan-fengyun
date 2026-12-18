import type { NextConfig } from 'next';

const nextConfig: NextConfig = {
  // 静态站点输出到 out/，供托管与 Electron 共用
  output: 'export',
  images: {
    unoptimized: true,
  },
};

export default nextConfig;
