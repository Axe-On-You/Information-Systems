import react from '@vitejs/plugin-react'
import process from 'node:process'
import { defineConfig, loadEnv } from 'vite'

export default defineConfig(({ mode }) => ({
  plugins: [react()],
  server: {
    port: 5174,
    proxy: {
      '/api': {
        target: loadEnv(mode, process.cwd(), 'LAB2_').LAB2_API_ORIGIN || 'http://127.0.0.1:8082',
        changeOrigin: true,
      },
    },
  },
}))
