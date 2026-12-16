import i18next from 'i18next'
import { useSyncExternalStore } from 'react'
import { api, getToken } from './api.js'
import { loadLanguage } from './i18n.js'
import { toast } from './toast.js'

// Language and theme are kept in this browser, and on the server for whoever is logged in. index.html reads the same
// two keys before the first paint.
const prefersLight = matchMedia('(prefers-color-scheme: light)')
const listeners = new Set()
let theme = localStorage.getItem('theme') ?? 'system'
let changes = 0

const shownTheme = () => (theme === 'system' ? (prefersLight.matches ? 'light' : 'dark') : theme)

function showTheme() {
  const shown = shownTheme()
  document.documentElement.dataset.theme = shown
  document.querySelector('meta[name="theme-color"]').content = shown === 'light' ? '#fbf7f6' : '#090505'
  listeners.forEach((listener) => listener())
}
prefersLight.addEventListener('change', showTheme)

function setTheme(next) {
  theme = next
  localStorage.setItem('theme', next)
  showTheme()
}

async function setLanguage(next) {
  const language = await loadLanguage(next)
  localStorage.setItem('language', language)
  Object.assign(document.documentElement, { lang: language, dir: i18next.dir() })
}

/** Before the first render. */
export async function startPreferences() {
  showTheme()
  await setLanguage(localStorage.getItem('language'))
}

/** change is {language} or {theme}. Shown at once, then saved. */
export async function changePreferences(change) {
  changes++
  try {
    if (change.theme) setTheme(change.theme)
    if (change.language) await setLanguage(change.language)
    if (getToken()) await api('/me/preferences', { method: 'PUT', body: change })
  } catch (error) {
    toast(error.message)
  }
}

/** After a login, also on another device: what they chose before. Not if they changed something in the meantime. */
export async function loadPreferences() {
  const before = changes
  const saved = await api('/me').catch(() => null) // the page they are on shows the error
  if (!saved || changes !== before) return
  setTheme(saved.theme)
  await setLanguage(saved.language)
}

function subscribe(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

/** What was chosen (it can be system), and what is shown. */
export const useTheme = () => [useSyncExternalStore(subscribe, () => theme), useSyncExternalStore(subscribe, shownTheme)]
