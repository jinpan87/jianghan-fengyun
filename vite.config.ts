import { rmSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vite';

const root = path.dirname(fileURLToPath(import.meta.url));

// 网页托管用绝对路径；Electron 打包时设置 VITE_BASE=./
const base = process.env.VITE_BASE || '/';

export default defineConfig({
  base,
  server: {
    host: '127.0.0.1',
    port: 4731,
  },
  preview: {
    host: '127.0.0.1',
    port: 4732,
  },
  plugins: [
    {
      name: 'omit-cursor-assets-from-dist',
      closeBundle() {
        // 安装包由 publish-app 资产通道托管，不打进静态构建产物
        rmSync(path.join(root, 'dist/__cursor'), { recursive: true, force: true });
      },
    },
  ],
});
