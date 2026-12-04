import { defineConfig } from 'vite';

export default defineConfig({
  base: './',
  server: { host: '127.0.0.1', port: 5183 },
  preview: { host: '127.0.0.1', port: 4183 },
  build: { target: 'es2022', chunkSizeWarningLimit: 4000 },
});
