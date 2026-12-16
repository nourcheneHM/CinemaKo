import { useSyncExternalStore } from 'react'
import { api } from './api.js'

const KEY = 'offlineTickets'
// Only where it helps and the screen is nobody else's: phones, tablets and the installed app
const isOwnDevice = () => matchMedia('(pointer: coarse), (display-mode: standalone)').matches

/** The bookings whose tickets are saved on this device, with their QR code as qr. Without those that are over. */
export function savedTickets(now = new Date().toISOString()) {
  return JSON.parse(localStorage.getItem(KEY) ?? '[]').filter((ticket) => ticket.endsAt > now)
}

/** Keeps the tickets of what is still to come, so they open without a connection and without a login. */
export async function saveTickets(bookings, now = new Date().toISOString()) {
  if (!isOwnDevice()) return
  const before = savedTickets(now)
  const coming = bookings.filter((booking) => booking.status === 'PAID' && booking.endsAt > now)
  const tickets = await Promise.all(coming.map(async (booking) => ({
    ...booking,
    qr: before.find((ticket) => ticket.id === booking.id)?.qr ?? (await toDataUrl(await api(`/bookings/${booking.id}/ticket`))),
  })))
  localStorage.setItem(KEY, JSON.stringify(tickets))
}

/** On every logout. */
export const forgetTickets = () => localStorage.removeItem(KEY)

const toDataUrl = (blob) => new Promise((resolve, reject) => {
  const reader = new FileReader()
  reader.onload = () => resolve(reader.result)
  reader.onerror = () => reject(reader.error)
  reader.readAsDataURL(blob)
})

function subscribe(listener) {
  window.addEventListener('online', listener)
  window.addEventListener('offline', listener)
  return () => {
    window.removeEventListener('online', listener)
    window.removeEventListener('offline', listener)
  }
}

export const useOnline = () => useSyncExternalStore(subscribe, () => navigator.onLine)

/** Only in a build: during development, Vite's files change all the time. */
export async function startWorker() {
  if (!import.meta.env.PROD || !navigator.serviceWorker) return
  const isFirstVisit = !navigator.serviceWorker.controller
  await navigator.serviceWorker.register('/sw.js')
  if (!isFirstVisit) return
  // What this page has loaded so far came before the worker, so it isn't saved yet
  const files = performance.getEntriesByType('resource').map(({ name }) => name).filter((url) => url.startsWith(`${window.location.origin}/assets/`))
  await (await caches.open('site')).addAll(['/', '/theme.js', ...new Set(files)])
}
