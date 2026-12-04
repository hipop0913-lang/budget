import preact from '@preact/preset-vite'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [preact()],
  build: { outDir: 'dist', sourcemap: false },
  server: { host: '127.0.0.1', port: 5173 },
})
