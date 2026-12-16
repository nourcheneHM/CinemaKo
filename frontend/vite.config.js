import { randomUUID } from 'node:crypto'
import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

/** What the pages may load. Whatever serves a build has to send this too: see "Security" in the README. */
function contentSecurityPolicy(apiUrl, nonce) {
  return Object.entries({
    'default-src': "'self'",
    'script-src': `'self'${nonce}`,
    'style-src': `'self'${nonce}`,
    'img-src': "'self' blob: data: https:", // blob: tickets, data: icons, https: the pictures admins link to
    'font-src': "'self' data:",
    'connect-src': `'self' ${apiUrl} ${apiUrl.replace(/^http/, 'ws')}`.trim(),
    'frame-src': 'https://www.youtube-nocookie.com', // trailers
    'object-src': "'none'",
    'base-uri': "'none'",
    // Stripe isn't here: people leave for its page, nothing of it is loaded into ours
    'form-action': "'self'",
    'frame-ancestors': "'none'",
  }).map(([what, from]) => `${what} ${from}`).join('; ')
}

// https://vite.dev/config/
export default defineConfig(({ command, mode }) => {
  const apiUrl = loadEnv(mode, process.cwd()).VITE_API_URL ?? ''
  // While developing, Vite puts scripts and styles of its own into the page. A build has none.
  const nonce = randomUUID()
  return {
    plugins: [react()],
    html: command === 'serve' && mode === 'development' ? { cspNonce: nonce } : undefined,
    server: {
      headers: { 'Content-Security-Policy': contentSecurityPolicy(apiUrl, ` 'nonce-${nonce}'`) },
      // The browser only talks to Vite, so the site also works from a phone on the same Wi-Fi (npm run dev -- --host)
      proxy: {
        '/api': {
          target: 'http://localhost:8080',
          // The phone's address isn't on the backend's CORS list, and to the browser this is the same site anyway
          configure: (proxy) => {
            proxy.on('proxyReq', (request) => request.removeHeader('origin'))
            proxy.on('proxyReqWs', (request) => request.removeHeader('origin'))
          },
          ws: true, // live seats
        },
      },
    },
    // npm run preview shows a build, on the same port and with the same proxy as npm run dev
    preview: { port: 5173, headers: { 'Content-Security-Policy': contentSecurityPolicy(apiUrl, '') } },
  }
})
