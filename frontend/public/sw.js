// Lets the website open without a connection. Only its own files: nothing under /api is ever kept here, so prices, seats
// and accounts are never out of date. The tickets are saved by src/offline.js.
// shortcut: files of older releases stay until the browser needs the space, delete them by name if releases get big
const CACHE = 'site'

self.addEventListener('install', () => self.skipWaiting())
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()))

self.addEventListener('fetch', (event) => {
  const { request } = event
  const { origin, pathname } = new URL(request.url)
  if (request.method !== 'GET' || origin !== self.location.origin || pathname.startsWith('/api/')) return
  event.respondWith(answer(event, request.mode === 'navigate' ? '/' : request, pathname.startsWith('/assets/')))
})

/** From the network, or the saved copy without one. Every page is the same index.html. Names in /assets change with their content. */
async function answer(event, key, neverChanges) {
  const cache = await caches.open(CACHE)
  const saved = await cache.match(key)
  if (saved && neverChanges) return saved
  try {
    const response = await fetch(event.request)
    if (response.ok) event.waitUntil(cache.put(key, response.clone()))
    return response
  } catch (error) {
    if (saved) return saved
    throw error
  }
}
