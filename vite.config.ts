import { defineConfig } from 'vitest/config';

export default defineConfig({
  base: './',
  server: {
    host: '127.0.0.1',
    port: 4731,
  },
  preview: {
    host: '127.0.0.1',
    port: 4732,
  },
  test: {
    include: ['src/**/*.test.ts'],
  },
});
