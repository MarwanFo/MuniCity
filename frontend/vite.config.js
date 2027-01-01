import { defineConfig } from 'vite';

export default defineConfig({
  base: '/municity/nouveau/',
  build: {
    outDir: '../src/main/webapp/nouveau',
    emptyOutDir: true,
    rollupOptions: {
      output: {
        entryFileNames: 'assets/app.js',
        chunkFileNames: 'assets/[name].js',
        assetFileNames: 'assets/[name][extname]',
      },
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/municity/api': 'http://127.0.0.1:8090',
    },
  },
});
