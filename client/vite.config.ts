import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// The API origin can be overridden when port 8080 is taken (KANSO_API_URL=http://localhost:8089).
const apiTarget = process.env.KANSO_API_URL ?? 'http://localhost:8080'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': apiTarget,
    },
  },
})
