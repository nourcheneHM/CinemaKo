import { useEffect, useMemo, useReducer, useState, useSyncExternalStore } from 'react'
import { api, getToken, subscribe } from './api.js'

/** Loads a path, again every pollMs if given. A null path loads nothing. Old data stays visible while reloading. */
export function useFetch(path, pollMs) {
  const [state, setState] = useState({})
  const [version, reload] = useReducer((n) => n + 1, 0)

  useEffect(() => {
    if (!path) return
    let stopped = false
    let timer
    async function load() {
      try {
        const data = await api(path)
        if (!stopped) setState({ path, data })
      } catch (error) {
        if (!stopped) setState((old) => ({ path, data: old.path === path ? old.data : undefined, error }))
      }
      if (pollMs && !stopped) timer = setTimeout(load, pollMs)
    }
    load()
    return () => {
      stopped = true
      clearTimeout(timer)
    }
  }, [path, pollMs, version])

  const current = state.path === path ? state : {}
  return { data: current.data, error: current.error, reload }
}

/** A file that needs the login header, so it can't be a plain link: url is a blob URL once it is loaded. */
export function useFile(path) {
  const file = useFetch(path)
  const [url, setUrl] = useState(null)
  useEffect(() => {
    if (!file.data) return
    const next = URL.createObjectURL(file.data)
    // oxlint-disable-next-line react/set-state-in-effect -- the URL must be created and revoked together
    setUrl(next)
    return () => URL.revokeObjectURL(next)
  }, [file.data])
  return { ...file, url }
}

/** Every film with its upcoming showtimes: nowShowing (the one that plays next first) and comingSoon. */
export function useProgramme(wanted = true) {
  const movies = useFetch(wanted ? '/movies' : null)
  const showtimes = useFetch(wanted ? '/showtimes' : null)
  const data = useMemo(() => {
    if (!movies.data || !showtimes.data) return undefined
    const films = movies.data.map((movie) => ({ ...movie, showtimes: showtimes.data.filter((s) => s.movieId === movie.id) }))
    return {
      nowShowing: films.filter((film) => film.showtimes.length)
        .sort((a, b) => a.showtimes[0].startsAt.localeCompare(b.showtimes[0].startsAt)),
      comingSoon: films.filter((film) => !film.showtimes.length)
        .sort((a, b) => (a.releaseDate ?? '9').localeCompare(b.releaseDate ?? '9')),
    }
  }, [movies.data, showtimes.data])
  function reload() {
    movies.reload()
    showtimes.reload()
  }
  return { data, error: movies.error ?? showtimes.error, reload }
}

/** The logged-in user, or null. The role here only decides what to show; the server checks every request. */
export function useUser() {
  const token = useSyncExternalStore(subscribe, getToken)
  if (!token) return null
  try {
    const claims = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')))
    return { isAdmin: claims.role === 'ADMIN' }
  } catch {
    return null
  }
}

/** Runs an async action, tracking whether it is busy and its error message. */
export function useAction(action) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  async function run(...args) {
    setBusy(true)
    setError(null)
    try {
      return await action(...args)
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }
  return { run, busy, error }
}

function subscribeScroll(listener) {
  window.addEventListener('scroll', listener, { passive: true })
  return () => window.removeEventListener('scroll', listener)
}

/** Whether the page is scrolled further than this many pixels. */
export const useScrolled = (distance) => useSyncExternalStore(subscribeScroll, () => window.scrollY > distance)

/** Seconds left until an ISO date, updated every second, never below 0. */
export function useSecondsLeft(until) {
  const [, tick] = useReducer((n) => n + 1, 0)
  useEffect(() => {
    if (!until) return
    const timer = setInterval(tick, 1000)
    return () => clearInterval(timer)
  }, [until])
  // oxlint-disable-next-line react/purity -- a clock has to read the time
  return until ? Math.max(0, Math.ceil((Date.parse(until) - Date.now()) / 1000)) : 0
}
