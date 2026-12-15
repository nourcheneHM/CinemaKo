import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    // The browser only talks to Vite, so the site also works from a phone on the same Wi-Fi (npm run dev -- --host)
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        // The phone's address isn't on the backend's CORS list, and to the browser this is the same site anyway
        configure: (proxy) => proxy.on('proxyReq', (request) => request.removeHeader('origin')),
      },
    },
  },
})
