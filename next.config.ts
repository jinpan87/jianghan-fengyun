import type { NextConfig } from 'next';

const nextConfig: NextConfig = {
  // 静态导出：托管与 Electron 都使用 out/
  output: 'export',
  images: {
    unoptimized: true,
  },
};

export default nextConfig;
