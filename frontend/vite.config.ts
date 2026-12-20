import { fileURLToPath, URL } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    // Development only: the browser talks to one origin and Vite forwards /api to the backend,
    // so the player's seat cookie (Path=/api, SameSite=Strict) is kept and sent without CORS.
    // ws: true also forwards the live-update WebSocket at /api/live (LS-6).
    proxy: { '/api': { target: 'http://localhost:8080', ws: true } },
  },
})
