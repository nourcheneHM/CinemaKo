import i18next, { t } from 'i18next'
import { dayKey } from './diary.js'
import { mark } from './i18n.js'

// Tunisian French and Arabic, so that prices and months are written as they are here
const LOCALES = { fr: 'fr-TN', en: 'en-GB', ar: 'ar-TN' }
const made = new Map()

function inLanguage(Format, options) {
  const name = `${i18next.language} ${JSON.stringify(options)}`
  if (!made.has(name)) made.set(name, new Format(LOCALES[i18next.language], options))
  return made.get(name)
}

/** The only place prices are formatted. Amounts always come from the server. */
export const price = (amount) => inLanguage(Intl.NumberFormat, { style: 'currency', currency: 'TND' }).format(amount)

/** Dates in the language of the website. options are those of Intl.DateTimeFormat. */
export const dateFormat = (options) => inLanguage(Intl.DateTimeFormat, options)

export const formatTime = (iso) => dateFormat({ hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).format(new Date(iso))
export const formatDate = (iso) => dateFormat({ day: 'numeric', month: 'long' }).format(new Date(iso))
export const formatDay = (iso) => dateFormat({ weekday: 'long', day: 'numeric', month: 'long' }).format(new Date(iso))
export const formatShort = (iso) =>
  t('{{day}}, {{time}}', { day: dateFormat({ weekday: 'short', day: 'numeric', month: 'short' }).format(new Date(iso)), time: formatTime(iso) })

/** "Thu 17 Dec, 18:00 to 21:00", with the second day only if it is another one. */
export const formatRange = (from, to) =>
  t('{{from}} to {{to}}', { from: formatShort(from), to: formatDay(from) === formatDay(to) ? formatTime(to) : formatShort(to) })

export function formatDuration(minutes) {
  const hours = Math.floor(minutes / 60)
  return hours ? t('{{hours}} h {{minutes}}', { hours, minutes: String(minutes % 60).padStart(2, '0') }) : t('{{minutes}} min', { minutes })
}

export const formatCountdown = (seconds) =>
  `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`

/** A whole number. */
export const percent = (part, whole) => (whole ? Math.round((part / whole) * 100) : 0)

const plain = (text) => text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
/** Whether a film's title contains the words, ignoring capitals and accents. */
export const matchesTitle = (film, query) => plain(query).split(/\s+/).every((word) => plain(film.title).includes(word))

export const STATUS_NAMES = { HELD: mark('Waiting for payment'), PAID: mark('Paid'), CANCELLED: mark('Not completed'), REFUNDED: mark('Refunded') }

export const REQUEST_STATUS = { PENDING: mark('Waiting for an answer'), APPROVED: mark('Approved'), REJECTED: mark('Rejected'), CANCELLED: mark('Cancelled') }

/** The name they gave, or else the email. */
export const customerName = ({ name, email }) => name ?? (email.endsWith('@deleted.invalid') ? t('Deleted account') : email)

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

/** Showtimes (already sorted by the server) as [[day, showtimes], ...]. The day is a dayKey. */
export const groupByDay = (showtimes) => [...Map.groupBy(showtimes, (s) => dayKey(new Date(s.startsAt)))]
