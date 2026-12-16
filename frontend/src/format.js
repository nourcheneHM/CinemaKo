const dinars = new Intl.NumberFormat('fr-TN', { style: 'currency', currency: 'TND' })

/** The only place prices are formatted. Amounts always come from the server. */
export const price = (amount) => dinars.format(amount)

const time = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' })
const day = new Intl.DateTimeFormat('en-GB', { weekday: 'long', day: 'numeric', month: 'long' })
const date = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'long' })
const shortDay = new Intl.DateTimeFormat('en-GB', { weekday: 'short', day: 'numeric', month: 'short' })

export const formatTime = (iso) => time.format(new Date(iso))
export const formatDate = (iso) => date.format(new Date(iso))
export const formatDay = (iso) => day.format(new Date(iso))
export const formatShort = (iso) => `${shortDay.format(new Date(iso))}, ${formatTime(iso)}`

/** "Thu 17 Dec, 18:00 to 21:00", with the second day only if it is another one. */
export const formatRange = (from, to) =>
  `${formatShort(from)} to ${formatDay(from) === formatDay(to) ? formatTime(to) : formatShort(to)}`

export function formatDuration(minutes) {
  const hours = Math.floor(minutes / 60)
  return hours ? `${hours} h ${String(minutes % 60).padStart(2, '0')}` : `${minutes} min`
}

export const formatCountdown = (seconds) =>
  `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`

/** A whole number. */
export const percent = (part, whole) => (whole ? Math.round((part / whole) * 100) : 0)

const plain = (text) => text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
/** Whether a film's title contains the words, ignoring capitals and accents. */
export const matchesTitle = (film, query) => plain(query).split(/\s+/).every((word) => plain(film.title).includes(word))

export const STATUS_NAMES = { HELD: 'Waiting for payment', PAID: 'Paid', CANCELLED: 'Not completed', REFUNDED: 'Refunded' }

export const REQUEST_STATUS = { PENDING: 'Waiting for an answer', APPROVED: 'Approved', REJECTED: 'Rejected', CANCELLED: 'Cancelled' }

/** The name they gave, or else the email. */
export const customerName = ({ name, email }) => name ?? (email.endsWith('@deleted.invalid') ? 'Deleted account' : email)

/** ISO date to the local value a datetime-local input needs. */
export function toLocalInput(iso) {
  const date = new Date(iso)
  return new Date(date - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16)
}

export function youtubeId(url) {
  return url?.match(/(?:youtube(?:-nocookie)?\.com\/(?:watch\?(?:.*&)?v=|embed\/)|youtu\.be\/)([\w-]{11})/)?.[1]
}

/** A wide picture when TMDB has none: a frame from the trailer (its thumbnail usually has text on it). */
export function stillUrl(movie) {
  const id = youtubeId(movie.trailerUrl)
  return id ? `https://i.ytimg.com/vi/${id}/maxres2.jpg` : movie.posterUrl ?? undefined
}

/** Showtimes (already sorted by the server) as [[day, showtimes], ...]. */
export const groupByDay = (showtimes) => [...Map.groupBy(showtimes, (s) => formatDay(s.startsAt))]
