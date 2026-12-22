import { defineConfig } from 'vite';
export default defineConfig({
  publicDir: 'assets',
  build: { target: 'es2020', outDir: 'dist', assetsDir: '_app', cssCodeSplit: true },
});
