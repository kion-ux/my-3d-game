import { defineConfig } from 'vite';
import { resolve } from 'node:path';

export default defineConfig({
  base: './',
  server: { host: '127.0.0.1', port: 5173 },
  build: {
    target: 'es2022',
    rollupOptions: { input: { main: resolve(process.cwd(), 'index.html') } },
    chunkSizeWarningLimit: 1600,
  },
});
