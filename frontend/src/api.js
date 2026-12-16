import i18next, { t } from 'i18next'
import { stored } from './i18n.js'

// Empty means the same address as the website: Vite passes /api on to the backend (vite.config.js)
export const API_URL = import.meta.env.VITE_API_URL ?? ''
const KEY = 'token'

let token = sessionStorage.getItem(KEY)
const listeners = new Set()
let onUnauthorized = () => {}

export function setToken(next) {
  token = next
  if (next) sessionStorage.setItem(KEY, next)
  else sessionStorage.removeItem(KEY)
  listeners.forEach((listener) => listener())
}

export function subscribe(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export const getToken = () => token

export function setUnauthorizedHandler(handler) {
  onUnauthorized = handler
}

export class ApiError extends Error {
  constructor(status, message) {
    super(message)
    this.status = status
  }
}

/** Returns parsed JSON, a Blob for images and calendar files, or null when there is no body. Throws ApiError with a readable message. */
export async function api(path, { method = 'GET', body } = {}) {
  // An ended login must not stop someone from logging in again
  const sentToken = path.startsWith('/auth/') ? null : token
  const headers = { 'Accept-Language': i18next.language }
  if (sentToken) headers.Authorization = `Bearer ${sentToken}`
  if (body) headers['Content-Type'] = 'application/json'

  let response
  try {
    response = await fetch(`${API_URL}/api${path}`, { method, headers, body: body && JSON.stringify(body) })
  } catch {
    throw new ApiError(0, t('The server can’t be reached. Check your connection and try again.'))
  }

  if (response.ok) {
    const type = response.headers.get('Content-Type') ?? ''
    if (type.startsWith('image/') || type.startsWith('text/calendar')) return response.blob()
    return type.includes('json') ? response.json() : null
  }

  // A 401 from the login form means a wrong password, not an expired login
  if (response.status === 401 && !path.startsWith('/auth/')) {
    if (token === sentToken) setToken(null)
    onUnauthorized()
    throw new ApiError(401, t('Log in to continue.'))
  }
  const problem = await response.json().catch(() => null)
  throw new ApiError(response.status, messageFor(response.status, problem?.detail))
}

function messageFor(status, detail) {
  if (detail && detail !== 'Invalid request content.') return stored(detail)
  if (status === 400) return t('Some details aren’t valid. Check the form and try again.')
  if (status === 403) return t('Your account can’t do this.')
  if (status === 404) return t('This doesn’t exist, or is no longer available.')
  return t('Something went wrong on the server. Try again in a moment.')
}
