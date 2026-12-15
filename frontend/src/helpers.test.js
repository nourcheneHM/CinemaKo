import assert from 'node:assert/strict'
import { test } from 'node:test'
import { formatCountdown, formatDuration, matchesTitle, price, stillUrl, toLocalInput, youtubeId } from './format.js'
import { strength } from './password.js'
import { curve, facing, seatState, toggleSeat } from './seats.js'
import { arrange } from './table.js'

test('prices are shown in dinars with three decimals', () => {
  assert.match(price(13.5), /^13,500\s(DT|TND)$/)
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
