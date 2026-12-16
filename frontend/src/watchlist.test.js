import assert from 'node:assert/strict'
import { test } from 'node:test'
import { runnerImport } from 'vite'
import { loadLanguage } from './i18n.js'

await loadLanguage('en')

const storage = new Map()
globalThis.sessionStorage = { getItem: (key) => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: (key) => storage.delete(key) }
const sent = []
let refuse = false
globalThis.fetch = async (url, { method }) => {
  sent.push(`${method} ${url}`)
  if (method !== 'GET') return new Response(refuse ? '{}' : null, { status: refuse ? 500 : 204 })
  return new Response('[1]', { headers: { 'Content-Type': 'application/json' } })
}

// One module, so that all three share their state
const all = { name: 'all', resolveId: (id) => (id === 'all' ? '\0all' : null), load: (id) => (id === '\0all' ? "export { saveFilm, loadWatchlist } from '/src/watchlist.js'; export { getToasts, dismiss } from '/src/toast.js'; export { setToken } from '/src/api.js'" : null) }
const { module: { saveFilm, loadWatchlist, getToasts, dismiss, setToken } } = await runnerImport('all', { configFile: false, plugins: [all] })
/** What happened since the last call: [requests, toasts]. */
function news() {
  const result = [sent.splice(0), getToasts().map((toast) => toast.text)]
  getToasts().forEach((toast) => dismiss(toast.id))
  return result
}

test('hearts save, undo, and go back when the server refuses', async (t) => {
  t.mock.timers.enable({ apis: ['setTimeout'] }) // the toasts would keep the test alive
  await saveFilm(7, true)
  assert.deepEqual(news(), [[], []]) // logged out
  setToken('a')
  await Promise.all([loadWatchlist(), loadWatchlist()])
  assert.deepEqual(news(), [['GET /api/me/watchlist'], []])

  await saveFilm(7, true)
  const { name, run } = getToasts()[0].action
  assert.equal(name, 'Undo')
  assert.deepEqual(news(), [['PUT /api/me/watchlist/7'], ['Added to watchlist']])
  await run()
  assert.deepEqual(news(), [['DELETE /api/me/watchlist/7'], ['Removed from watchlist']])
  await saveFilm(1, true) // already saved before
  assert.deepEqual(news(), [[], []])

  refuse = true
  await saveFilm(7, true)
  const [requests, toasts] = news()
  assert.equal(requests.length, 1)
  assert.equal(toasts.length, 1)
  assert.notEqual(toasts[0], 'Added to watchlist')
  refuse = false
  await saveFilm(7, true)
  assert.deepEqual(news()[0], ['PUT /api/me/watchlist/7']) // so it was taken back

  setToken('b') // someone else
  await loadWatchlist()
  assert.deepEqual(news()[0], ['GET /api/me/watchlist'])
})
