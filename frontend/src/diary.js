import { t } from 'i18next'
import { mark } from './i18n.js'
import { monday } from './schedule.js'

// Pure helpers for the member area. Showings come from /me/diary, newest first.

/** Local day as "2026-12-16", for addresses and for comparing days. */
export const dayKey = (date) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`

/** The other way round, or null for anything that isn't a day. */
export function parseDay(text) {
  const [, year, month, day] = text?.match(/^(\d{4})-(\d\d)-(\d\d)$/)?.map(Number) ?? []
  const date = new Date(year, month - 1, day)
  return date.getMonth() === month - 1 && date.getDate() === day ? date : null
}

/** Counts calendar days, not 24 hours, so a change of clock can't shift it. */
export const addDays = (date, days) => new Date(date.getFullYear(), date.getMonth(), date.getDate() + days)

/** The same day some months away, or that month's last day. */
export function addMonths(date, months) {
  const last = new Date(date.getFullYear(), date.getMonth() + months + 1, 0)
  return new Date(last.getFullYear(), last.getMonth(), Math.min(date.getDate(), last.getDate()))
}

/** The whole weeks, from Monday, that this date's month touches. start is a Monday. */
export function monthDays(date, start) {
  const last = new Date(date.getFullYear(), date.getMonth() + 1, 0)
  const days = []
  for (let day = start; day <= last || days.length % 7; day = addDays(day, 1)) days.push(day)
  return days
}

/** "Starts in 2h 14m". Seconds only in the last minute. */
export function startsIn(seconds) {
  const minutes = Math.floor(seconds / 60)
  const hours = Math.floor(minutes / 60)
  const days = Math.floor(hours / 24)
  if (days) return t('Starts in {{days}}d {{hours}}h', { days, hours: hours % 24 })
  if (hours) return t('Starts in {{hours}}h {{minutes}}m', { hours, minutes: minutes % 60 })
  return minutes ? t('Starts in {{minutes}}m', { minutes }) : t('Starts in {{seconds}}s', { seconds })
}

/** The value that occurs most. On a tie, the one that comes first. */
function favourite(values) {
  const counts = [...Map.groupBy(values, (value) => value)]
  return counts.reduce((best, entry) => (entry[1].length > best[1].length ? entry : best))[0]
}

/** One year of the diary, or null without any films. best is the highest rated showing, if any has stars. */
export function recap(seen, year) {
  const shows = seen.filter((show) => new Date(show.startsAt).getFullYear() === year)
  if (!shows.length) return null
  const rated = shows.filter((show) => show.stars)
  return {
    shows,
    films: new Set(shows.map((show) => show.movieId)).size,
    minutes: shows.reduce((sum, show) => sum + show.durationMinutes, 0),
    genre: favourite(shows.map((show) => show.genre)),
    hall: favourite(shows.map((show) => show.hallName)),
    best: rated.length ? rated.reduce((best, show) => (show.stars > best.stars ? show : best)) : null,
  }
}

export const BADGES = [
  { name: mark('First film'), icon: 'film', how: mark('See a film with us'), earned: (seen) => seen.length >= 1 },
  { name: mark('Regular'), icon: 'ticket', how: mark('Come 10 times'), earned: (seen) => seen.length >= 10 },
  { name: mark('Night owl'), icon: 'moon', how: mark('See a film that starts at 21:00 or later'), earned: (seen) => seen.some((show) => new Date(show.startsAt).getHours() >= 21) },
  { name: mark('Explorer'), icon: 'compass', how: mark('See films of 3 different genres'), earned: (seen) => new Set(seen.map((show) => show.genre)).size >= 3 },
  { name: mark('Popcorn fan'), icon: 'snack', how: mark('Order snacks with a film'), earned: (seen) => seen.some((show) => show.snacks) },
]

/** upcoming has the next one first and includes what is on now, past the latest first. */
export function splitBookings(bookings, now) {
  const isAhead = (booking) => ['HELD', 'PAID'].includes(booking.status) && new Date(booking.endsAt) > now
  const byStart = (a, b) => a.startsAt.localeCompare(b.startsAt)
  return { upcoming: bookings.filter(isAhead).sort(byStart), past: bookings.filter((booking) => !isAhead(booking)).sort(byStart).reverse() }
}

/** Paid tickets still to use before Monday. */
export const ticketsThisWeek = (bookings, now) =>
  splitBookings(bookings, now).upcoming.filter((booking) => booking.status === 'PAID' && new Date(booking.startsAt) < monday(now, 1)).length

/** From this many films seen with us. Only a title: it changes no price. */
const TIERS = [[mark('Bronze'), 0], [mark('Silver'), 5], [mark('Gold'), 15]]

/** next is null at the top. */
export function tierOf(visits) {
  const i = TIERS.findLastIndex(([, from]) => visits >= from)
  const above = TIERS[i + 1]
  return { name: TIERS[i][0], next: above ? { name: above[0], left: above[1] - visits } : null }
}

/** For the avatar: "LS" for Leila Ben Salah, or the first letter of the email. */
export function initials({ name, email }) {
  const words = name?.trim().split(/\s+/) ?? []
  const picked = words.length > 1 ? [words[0], words.at(-1)] : [words[0] || email]
  return picked.map((word) => [...word][0]).join('').toUpperCase()
}
