import assert from 'node:assert/strict'
import { test } from 'node:test'
import { addDays, addMonths, BADGES, dayKey, initials, monthDays, parseDay, recap, splitBookings, startsIn, ticketsThisWeek, tierOf } from './diary.js'
import { customerName, formatCountdown, formatDate, formatDuration, formatRange, formatTime, matchesTitle, price, stillUrl, toLocalInput, youtubeId } from './format.js'
import { strength } from './password.js'
import { dominantColours } from './foil.js'
import { byMood, MOODS } from './moods.js'
import { bestAvailable, curve, facing, seatState, toggleSeat, withLive } from './seats.js'
import { layoutWeek, monday } from './schedule.js'
import { changeQuantity, orderOf, snackNames } from './snacks.js'
import { loadLanguage } from './i18n.js'
import { arrange } from './table.js'

await loadLanguage('en')

test('prices in dinars with three decimals, and dates, in every language', async () => {
  const written = {}
  for (const language of ['fr', 'ar', 'en']) {
    await loadLanguage(language)
    written[language] = [price(1213.5), formatDate('2026-12-17T12:00:00Z'), formatTime('2026-12-17T18:05:00'), formatDuration(166)].map((text) => text.replaceAll(/[\u200e\u200f]/g, '').replaceAll(/\s/g, ' '))
  }
  assert.deepEqual(written, {
    fr: ['1 213,500 DT', '17 décembre', '18:05', '2 h 46'],
    ar: ['1.213,500 د.ت.', '17 ديسمبر', '18:05', '2 س 46 د'],
    en: ['TND 1,213.500', '17 December', '18:05', '2 h 46'],
  })
  assert.equal(await loadLanguage('anything else'), 'fr')
  await loadLanguage('en')
})

test('youtubeId reads every common link and nothing else', () => {
  for (const url of ['https://www.youtube.com/watch?v=Way9Dexny3w', 'https://www.youtube.com/watch?t=3&v=Way9Dexny3w',
    'https://youtu.be/Way9Dexny3w?si=x', 'https://www.youtube.com/embed/Way9Dexny3w']) {
    assert.equal(youtubeId(url), 'Way9Dexny3w')
  }
  assert.equal(youtubeId('https://example.com/trailer.mp4'), undefined)
  assert.equal(youtubeId(null), undefined)
  assert.equal(stillUrl({ posterUrl: null, trailerUrl: null }), undefined)
})

test('durations, countdowns and form dates', () => {
  assert.equal(formatDuration(166), '2 h 46')
  assert.equal(formatDuration(45), '45 min')
  assert.equal(formatCountdown(605), '10:05')
  const iso = '2026-12-16T13:00:00.000Z'
  assert.equal(new Date(toLocalInput(iso)).toISOString(), iso)
})

test('couple seats are selected and removed as a pair', () => {
  const single = { id: 1, pairId: null }
  const left = { id: 2, pairId: 3 }
  const right = { id: 3, pairId: 2 }
  assert.deepEqual(toggleSeat([1], left), [1, 2, 3])
  assert.deepEqual(toggleSeat([1, 2, 3], right), [1])
  assert.deepEqual(toggleSeat([1], single), [])
})

/** Rows of seats as text, the first one nearest the screen: . free, x taken, w wheelchair, cc a couple seat, space an aisle. */
function hall(...rows) {
  const seats = rows.flatMap((row, z) => [...row].flatMap((mark, x) => (mark === ' ' ? [] : [{
    id: z * 100 + x + 1, rowLabel: 'ABCDE'[z], number: x + 1, x: x * 0.6, z: z * 1.2, status: mark === 'x' ? 'BOOKED' : 'FREE',
    type: { w: 'WHEELCHAIR', c: 'COUPLE' }[mark] ?? 'STANDARD', pairId: null,
  }])))
  seats.filter((seat) => seat.type === 'COUPLE').forEach((seat, i, couples) => { seat.pairId = couples[i ^ 1].id })
  return seats
}
const best = (rows, count) => bestAvailable(hall(...rows), count)?.map((seat) => `${seat.rowLabel}${seat.number}`)

test('best available: the free neighbours closest to the middle of the hall', () => {
  assert.deepEqual(best(['.....', '.....', '.....'], 1), ['B3'])
  assert.deepEqual(best(['.....', '.....', '.....'], 3), ['B2', 'B3', 'B4'])
  assert.deepEqual(best(['.....', '..x..', 'x....'], 3), ['A2', 'A3', 'A4']) // B has only two on each side
  assert.deepEqual(best(['.....', 'xxxxx', 'xxxx.'], 5), ['A1', 'A2', 'A3', 'A4', 'A5'])
  assert.equal(best(['..x..', '.x.x.'], 3), undefined)
  assert.equal(best(['...'], 4), undefined)
})

test('best available: not across an aisle, half a couple seat or a wheelchair space', () => {
  assert.deepEqual(best(['.. ...'], 3), ['A4', 'A5', 'A6'])
  assert.equal(best(['.. ..'], 3), undefined)
  assert.equal(best(['cccc'], 1), undefined)
  assert.deepEqual(best(['cccccc'], 2), ['A3', 'A4'])
  assert.equal(best(['cccc'], 3), undefined)
  assert.deepEqual(best(['.cc.'], 4), ['A1', 'A2', 'A3', 'A4'])
  assert.equal(best(['.w.'], 2), undefined)
})

test('rows bend towards the screen evenly and seats turn to the middle', () => {
  assert.equal(curve(0), 0)
  assert.equal(curve(-4), curve(4))
  assert.ok(curve(5) > curve(4))
  assert.equal(facing(-4), -facing(4))
  assert.ok(facing(4) > 0)
})

test('my own held seat is mine, someone else’s can’t look selected', () => {
  const seat = { id: 1, rowLabel: 'A', number: 1, status: 'HELD' }
  assert.equal(seatState(seat, [], ['A1']), 'mine')
  assert.equal(seatState(seat, [1], []), 'HELD')
  assert.equal(seatState({ ...seat, status: 'FREE' }, [1], []), 'selected')
})

test('search finds titles whatever the capitals, accents or word order', () => {
  const film = { title: 'Le Fabuleux Destin d’Amélie Poulain' }
  for (const query of ['amelie', 'AMÉLIE', 'poulain destin', ' fabuleux ']) assert.ok(matchesTitle(film, query.trim()), query)
  assert.ok(!matchesTitle(film, 'amelie 2'))
})

test('strength: short is never good, longer and more varied is better', () => {
  assert.equal(strength('Ab1!efghi'), 0)
  assert.equal(strength('1212121212121212'), 1)
  assert.equal(strength('abcdefghij'), 1)
  assert.equal(strength('correct-horse'), 2)
  assert.equal(strength('battery staple lamp 9'), 4)
})

test('tables search, sort and page', () => {
  const rows = [{ n: 10, day: 'Monday' }, { n: 9, day: 'Tuesday' }, { n: null, day: 'Sunday' }]
  const columns = [{ value: (r) => r.n }, { value: (r) => r.day }]
  const numbers = (options) => arrange(rows, columns, options).rows.map((r) => r.n)
  assert.deepEqual(numbers({ sort: { index: 0 } }), [9, 10, null])
  assert.deepEqual(numbers({ sort: { index: 0, down: true } }), [10, 9, null])
  assert.deepEqual(numbers({ query: 'DAY 9' }), [9])
  assert.deepEqual(rows.map((r) => r.n), [10, 9, null]) // the original order is untouched
  // The last page of a search that became shorter
  const view = arrange(rows, columns, { page: 7, size: 2 })
  assert.deepEqual([view.page, view.pages, view.total, view.first, view.rows.length], [1, 2, 3, 2, 1])
})

test('snack orders: from a booking, one more or less, and as text', () => {
  const snacks = [{ snackId: 1, name: 'Popcorn', quantity: 2, points: 0 }, { snackId: 1, name: 'Popcorn', quantity: 1, points: 100 },
    { snackId: null, name: 'Deleted since', quantity: 1, points: 0 }]
  const order = orderOf({ snacks })
  assert.deepEqual(order, { quantities: { 1: 2 }, freeSnackId: 1 })
  assert.deepEqual(changeQuantity(order, 2, 1), { quantities: { 1: 2, 2: 1 }, freeSnackId: 1 })
  assert.deepEqual(changeQuantity(changeQuantity(order, 1, -1), 1, -1).quantities, {})
  assert.deepEqual(changeQuantity(order, 2, -1).quantities, { 1: 2 })
  assert.equal(changeQuantity({ quantities: { 1: 10 } }, 1, 1).quantities[1], 10)
  assert.equal(snackNames(snacks.slice(0, 2)), 'Popcorn × 2, Popcorn (free)')
})

test('the week starts on Monday, also seen from a Sunday', () => {
  for (const day of [14, 17, 20]) assert.equal(monday(new Date(2026, 11, day, 23)).getTime(), new Date(2026, 11, 14).getTime())
  assert.equal(monday(new Date(2026, 11, 20), 1).getTime(), new Date(2026, 11, 21).getTime())
  assert.equal(monday(new Date(2026, 11, 31), 1).getTime(), new Date(2027, 0, 4).getTime())
})

test('the schedule splits blocks at midnight and cuts them at the ends of the week', () => {
  const iso = (day, hour) => new Date(2026, 11, day, hour).toISOString()
  const block = (id, from, to) => ({ id, startsAt: iso(...from), endsAt: iso(...to) })
  const { days, first, last } = layoutWeek([block(1, [14, 14], [14, 17]), block(2, [15, 21], [16, 2]), block(3, [13, 22], [14, 1]), block(4, [21, 9], [21, 12])], new Date(2026, 11, 14))
  const parts = days.map((day) => day.parts.map(({ block, from, to }) => [block.id, from, to]))
  assert.deepEqual(parts.slice(0, 3), [[[1, 14, 17], [3, 0, 1]], [[2, 21, 24]], [[2, 0, 2]]])
  assert.equal(parts.slice(3).flat().length, 0)
  assert.deepEqual([first, last], [0, 24])
  assert.deepEqual([layoutWeek([], new Date()).first, layoutWeek([], new Date()).last], [12, 24])
})

test('ranges name the second day only when it differs, and customers without a name show their email', () => {
  const at = (day, hour) => new Date(2026, 11, day, hour).toISOString()
  assert.match(formatRange(at(17, 18), at(17, 21)), /^Thu,? 17 Dec, 18:00 to 21:00$/)
  assert.match(formatRange(at(17, 18), at(18, 1)), /^Thu,? 17 Dec, 18:00 to Fri,? 18 Dec, 01:00$/)
  assert.equal(customerName({ name: null, email: 'a@b.c' }), 'a@b.c')
  assert.equal(customerName({ name: null, email: 'x@deleted.invalid' }), 'Deleted account')
})

test('the calendar counts days and months', () => {
  assert.equal(dayKey(parseDay('2026-12-06')), '2026-12-06')
  for (const wrong of [null, '', '2026-02-30', '2026-13-01', 'today']) assert.equal(parseDay(wrong), null)
  assert.equal(dayKey(addDays(parseDay('2026-12-30'), 3)), '2027-01-02')
  assert.equal(dayKey(addMonths(parseDay('2027-01-31'), 1)), '2027-02-28')
  assert.equal(dayKey(addMonths(parseDay('2026-12-15'), -12)), '2025-12-15')
  const days = (text) => { const date = parseDay(text); return monthDays(date, monday(new Date(date.getFullYear(), date.getMonth(), 1))).map(dayKey) }
  assert.deepEqual([days('2026-12-16').length, days('2026-12-16')[0], days('2026-12-16').at(-1)], [35, '2026-11-30', '2027-01-03'])
  assert.equal(days('2027-02-10').length, 28) // starts on a Monday and ends on a Sunday
  assert.equal(days('2026-08-10').length, 42)
})

test('countdown on the ticket stub', () => {
  assert.deepEqual([8040, 8039, 3600, 3599, 60, 59, 1, 97_200].map(startsIn),
    ['Starts in 2h 14m', 'Starts in 2h 13m', 'Starts in 1h 0m', 'Starts in 59m', 'Starts in 1m', 'Starts in 59s', 'Starts in 1s', 'Starts in 1d 3h'])
})

test('yearly recap and badges', () => {
  const show = (movieId, startsAt, genre, stars = null, snacks = false) => ({ movieId, startsAt, genre, stars, snacks, title: `Film ${movieId}`, hallName: movieId === 2 ? 'B' : 'A', durationMinutes: 100 })
  const seen = [show(1, '2026-06-02T18:00', 'Drama', 4), show(1, '2026-05-02T20:59', 'Drama', 4), show(2, '2026-04-02T18:00', 'Action', 5), show(3, '2025-04-02T18:00', 'Thriller')]
  const { shows, ...year } = recap(seen, 2026)
  assert.deepEqual([shows.length, { ...year, best: year.best.title }], [3, { films: 2, minutes: 300, genre: 'Drama', hall: 'A', best: 'Film 2' }])
  assert.equal(recap(seen, 2025).best, null)
  assert.equal(recap(seen, 2024), null)

  const earned = (list) => BADGES.filter((badge) => badge.earned(list)).map((badge) => badge.name)
  assert.deepEqual(earned([]), [])
  assert.deepEqual(earned(seen), ['First film', 'Explorer'])
  assert.deepEqual(earned(Array(10).fill(show(1, '2026-06-02T21:00', 'Drama', null, true))), ['First film', 'Regular', 'Night owl', 'Popcorn fan'])
})

test('upcoming tickets: next first, until the film is over', () => {
  const now = new Date('2026-12-16T18:00Z') // a Wednesday
  const booking = (id, status, startsAt, endsAt = startsAt) => ({ id, status, startsAt: `2026-12-${startsAt}:00Z`, endsAt: `2026-12-${endsAt}:00Z` })
  const all = [booking(1, 'PAID', '22T18'), booking(2, 'PAID', '16T17', '16T19'), booking(3, 'PAID', '15T17'), booking(4, 'CANCELLED', '20T17'), booking(5, 'HELD', '19T17'), booking(6, 'PAID', '16T15', '16T18')]
  const { upcoming, past } = splitBookings(all, now)
  assert.deepEqual([upcoming.map((b) => b.id), past.map((b) => b.id)], [[2, 5, 1], [4, 6, 3]])
  assert.equal(ticketsThisWeek(all, now), 1) // not the hold, and not next Tuesday
})

test('member tiers and initials', () => {
  assert.deepEqual([0, 4, 5, 14, 15].map((visits) => tierOf(visits)), [
    { name: 'Bronze', next: { name: 'Silver', left: 5 } }, { name: 'Bronze', next: { name: 'Silver', left: 1 } },
    { name: 'Silver', next: { name: 'Gold', left: 10 } }, { name: 'Silver', next: { name: 'Gold', left: 1 } }, { name: 'Gold', next: null }])
  const email = 'sami@example.com'
  assert.deepEqual([{ name: 'Leila Ben Salah', email }, { name: ' amine ', email }, { name: null, email }].map(initials), ['LS', 'A', 'S'])
})

test('the mood filter keeps the films for that mood, on show or coming soon', () => {
  const film = (id, ...moods) => ({ id, moods })
  const programme = { nowShowing: [film(1, 'CRY', 'DATE_NIGHT'), film(2, 'LAUGH'), film(3)], comingSoon: [film(4, 'CRY'), { id: 5 }] }
  const ids = (mood) => Object.values(byMood(programme, mood)).map((films) => films.map(({ id }) => id))
  assert.deepEqual(ids('CRY'), [[1], [4]])
  assert.deepEqual(ids('LAUGH'), [[2], []])
  assert.deepEqual(ids('FAMILY'), [[], []])
  // What someone typed in the address
  for (const none of [null, '', 'cry', 'toString']) assert.equal(byMood(programme, none), programme)
  assert.equal(byMood(undefined, 'CRY'), undefined)
  assert.deepEqual(Object.keys(MOODS), ['DATE_NIGHT', 'FAMILY', 'THRILL', 'LAUGH', 'CRY'])
})

test('live messages replace every status', () => {
  const seats = [{ id: 1, status: 'FREE', x: 4 }, { id: 2, status: 'HELD' }, { id: 3, status: 'BOOKED' }, { id: 4, status: 'HELD' }]
  assert.deepEqual(withLive(seats, { held: [1], booked: [4] }), [{ id: 1, status: 'HELD', x: 4 }, { id: 2, status: 'FREE' }, { id: 3, status: 'FREE' }, { id: 4, status: 'BOOKED' }])
  assert.equal(withLive(seats, null), seats)
  assert.equal(withLive(undefined, { held: [], booked: [] }), undefined)
})

test('the colours of a ticket are the strongest two of the poster', () => {
  const pixels = (...groups) => groups.flatMap(([count, ...rgb]) => Array.from({ length: count }, () => [...rgb, 255]).flat())
  const hues = (...groups) => dominantColours(pixels(...groups)).map(({ h }) => h)
  // Mostly black and white, some orange, a little blue
  assert.deepEqual(hues([500, 5, 5, 5], [300, 250, 250, 250], [60, 255, 128, 0], [20, 0, 64, 255]), [30, 225])
  // Red lies on both sides of 0 degrees, and a second red isn't a second colour
  assert.deepEqual(hues([40, 255, 0, 10], [10, 255, 20, 0]), [358, 43])
  // Nothing but greys: the colours of the house
  assert.deepEqual(hues([100, 90, 90, 90]), [355, 40])
})
