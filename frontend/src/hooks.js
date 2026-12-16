import { useEffect, useMemo, useReducer, useRef, useState, useSyncExternalStore } from 'react'
import { api, API_URL, getToken, subscribe } from './api.js'
import { withLive } from './seats.js'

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

/**
 * The seats of a showing, like useFetch, kept up to date over a WebSocket. viewers is how many people are looking, or
 * null without a connection. Polling goes on, slower: it also frees seats whose hold just ran out.
 */
export function useLiveSeats(showtimeId) {
  const [live, setLive] = useState(null) // the last message, and the fetched seats that it is newer than
  const seatMap = useFetch(`/showtimes/${showtimeId}/seats`, live ? 15_000 : 5000)
  const fetched = useRef(undefined)
  useEffect(() => { fetched.current = seatMap.data }, [seatMap.data])

  useEffect(() => {
    let socket
    let timer
    let wait = 2000
    let stopped = false
    function connect() {
      socket = new WebSocket(`${(API_URL || window.location.origin).replace(/^http/, 'ws')}/api/showtimes/${showtimeId}/live`)
      socket.onmessage = ({ data }) => {
        wait = 2000
        if (!stopped) setLive({ ...JSON.parse(data), over: fetched.current })
      }
      socket.onclose = () => {
        if (stopped) return
        setLive(null)
        timer = setTimeout(connect, wait)
        wait = Math.min(wait * 2, 60_000)
      }
    }
    connect()
    return () => {
      stopped = true
      clearTimeout(timer)
      socket.close()
      setLive(null)
    }
  }, [showtimeId])

  // Whatever arrived last is right, so a message counts until the next fetch
  const data = useMemo(() => (live && live.over === seatMap.data ? withLive(seatMap.data, live) : seatMap.data), [seatMap.data, live])
  return { ...seatMap, data, viewers: live?.viewers ?? null }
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
    return { isAdmin: claims.role === 'ADMIN', isStaff: claims.role === 'STAFF' }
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
