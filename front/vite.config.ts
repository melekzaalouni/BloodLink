import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { fileURLToPath } from 'node:url';

// base './' : le site marche dans un sous-dossier GitHub Pages (https://nom.github.io/depot/).
export default defineConfig({
  base: './',
  plugins: [react()],
  resolve: { alias: { '@instinct/files': fileURLToPath(new URL('./src/files-shim.tsx', import.meta.url)) } },
});
