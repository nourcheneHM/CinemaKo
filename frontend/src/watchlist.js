import { t } from 'i18next'
import { useEffect, useSyncExternalStore } from 'react'
import { api, getToken, subscribe as onToken } from './api.js'
import { toast } from './toast.js'

// One copy for the whole site, because every film card has a heart. null until it is loaded.
let ids = null
let loading = null
const listeners = new Set()

function set(next) {
  ids = next
  listeners.forEach((listener) => listener())
}

function subscribe(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

// Someone else may log in next
onToken(() => {
  loading = null
  set(null)
})

/** Once per login. After an error, the next call tries again. */
export function loadWatchlist() {
  const token = getToken()
  if (!token) return Promise.resolve()
  loading ??= api('/me/watchlist').then((list) => {
    if (getToken() === token) set(new Set(list))
  }, (error) => {
    if (getToken() === token) loading = null
    throw error
  })
  return loading
}

/** The saved film ids as a Set, or null when logged out or not loaded yet. */
export function useWatchlist() {
  const token = useSyncExternalStore(onToken, getToken)
  useEffect(() => {
    loadWatchlist().catch(() => {}) // a heart just stays empty; pressing it shows the error
  }, [token])
  return useSyncExternalStore(subscribe, () => ids)
}

/** Shows the change at once and takes it back if the server refuses. */
export async function saveFilm(id, saved, canUndo = true) {
  const change = (on) => set(new Set(on ? [...ids ?? [], id] : [...ids ?? []].filter((other) => other !== id)))
  try {
    await loadWatchlist()
    if (!ids || ids.has(id) === saved) return
    change(saved)
    await api(`/me/watchlist/${id}`, { method: saved ? 'PUT' : 'DELETE' }).catch((error) => {
      change(!saved)
      throw error
    })
    toast(saved ? t('Added to watchlist') : t('Removed from watchlist'), canUndo ? { name: t('Undo'), run: () => saveFilm(id, !saved, false) } : undefined)
  } catch (error) {
    toast(error.message)
  }
}
