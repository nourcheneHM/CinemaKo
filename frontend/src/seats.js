import { mark } from './i18n.js'

export const MAX_SEATS = 10

export const TYPE_NAMES = { STANDARD: mark('Standard'), VIP: mark('VIP'), COUPLE: mark('Couple'), WHEELCHAIR: mark('Wheelchair space') }

/** Metres between neighbouring seats in the database. */
export const SEAT_SPACING = 0.6

// Rows bend towards the screen at the sides. The database has them straight, so both views add the same curve.
const CURVE = 0.035
/** How much closer to the screen a seat is than the middle of its row, in metres. */
export const curve = (x) => CURVE * x * x
/** How far a seat turns to face the middle of the screen, in radians. */
export const facing = (x) => Math.atan(2 * CURVE * x)

export const seatLabel = (seat) => `${seat.rowLabel}${seat.number}`

/** Adds or removes a seat, together with its partner if it is half of a couple seat. */
export function toggleSeat(selectedIds, seat) {
  const ids = seat.pairId ? [seat.id, seat.pairId] : [seat.id]
  return selectedIds.includes(seat.id)
    ? selectedIds.filter((id) => !ids.includes(id))
    : [...selectedIds, ...ids]
}

/**
 * The count free seats next to each other that are closest to the middle of the hall, or null. Never across an aisle,
 * half of a couple seat, or a wheelchair space: whoever needs one chooses it.
 */
export function bestAvailable(seats, count) {
  const middle = (values) => (Math.min(...values) + Math.max(...values)) / 2
  const x = middle(seats.map((seat) => seat.x))
  const z = middle(seats.map((seat) => seat.z))
  let best = null
  let shortest = Infinity
  for (const row of Map.groupBy(seats, (seat) => seat.rowLabel).values()) {
    const inOrder = row.toSorted((a, b) => a.x - b.x)
    for (let start = 0; start + count <= inOrder.length; start++) {
      const group = inOrder.slice(start, start + count)
      const distance = Math.hypot((group[0].x + group.at(-1).x) / 2 - x, group[0].z - z)
      const fits = group.every((seat, i) => seat.status === 'FREE' && seat.type !== 'WHEELCHAIR'
        && (!seat.pairId || group.some((other) => other.id === seat.pairId))
        && (i === 0 || seat.x - group[i - 1].x < SEAT_SPACING * 1.5))
      if (fits && distance < shortest) [best, shortest] = [group, distance]
    }
  }
  return best
}

/** How a seat looks: mine, selected, HELD, BOOKED or FREE. */
export function seatState(seat, selectedIds, mineLabels) {
  if (mineLabels.includes(seatLabel(seat))) return 'mine'
  if (seat.status !== 'FREE') return seat.status
  return selectedIds.includes(seat.id) ? 'selected' : 'FREE'
}

/** The seats with the newest statuses from the live connection: {held: [id], booked: [id]}. Without it, as they are. */
export function withLive(seats, live) {
  if (!seats || !live) return seats
  const held = new Set(live.held)
  const booked = new Set(live.booked)
  return seats.map((seat) => ({ ...seat, status: booked.has(seat.id) ? 'BOOKED' : held.has(seat.id) ? 'HELD' : 'FREE' }))
}

/** Whether to skip the 3D hall: no graphics card, or a very small device. Hall3D measures the rest. */
export function isWeakDevice() {
  if (navigator.hardwareConcurrency <= 2 || navigator.deviceMemory <= 2) return true
  const gl = document.createElement('canvas').getContext('webgl2', { failIfMajorPerformanceCaveat: true })
  gl?.getExtension('WEBGL_lose_context')?.loseContext()
  return !gl
}
