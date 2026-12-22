import type { ClientRequest, IncomingMessage } from 'node:http'
import { fileURLToPath, URL } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import basicSsl from '@vitejs/plugin-basic-ssl'
import react from '@vitejs/plugin-react'
import { defineConfig, type ProxyOptions } from 'vite'
import { backendOrigin } from './src/dev/phoneOrigin.ts'

// Development only: the browser talks to one origin and Vite forwards /api to the backend,
// so the player's seat cookie (Path=/api, SameSite=Strict) is kept and sent without CORS.
// ws: true also forwards the live-update WebSocket at /api/live (LS-6).
const api: ProxyOptions = { target: 'http://localhost:8080', ws: true }

// `npm run dev:phone`: the seat cookie is Secure, so a phone on the same Wi-Fi needs https.
const apiForPhones: ProxyOptions = {
  ...api,
  configure: proxy => {
    const useBackendOrigin = (proxyRequest: ClientRequest, { headers }: IncomingMessage) => {
      const origin = backendOrigin(headers.origin, headers.host)
      if (origin) proxyRequest.setHeader('origin', origin)
    }
    proxy.on('proxyReq', useBackendOrigin)
    proxy.on('proxyReqWs', useBackendOrigin)
  },
}

export default defineConfig(({ mode }) => ({
  plugins: [react(), tailwindcss(), ...(mode === 'phone' ? [basicSsl()] : [])],
  // Its own cache, so it can run beside the normal dev server.
  cacheDir: mode === 'phone' ? 'node_modules/.vite-phone' : undefined,
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    host: mode === 'phone',
    proxy: { '/api': mode === 'phone' ? apiForPhones : api },
  },
}))
