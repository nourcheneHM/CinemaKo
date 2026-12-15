export const MAX_SEATS = 10

export const TYPE_NAMES = { STANDARD: 'Standard', VIP: 'VIP', COUPLE: 'Couple', WHEELCHAIR: 'Wheelchair space' }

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

/** How a seat looks: mine, selected, HELD, BOOKED or FREE. */
export function seatState(seat, selectedIds, mineLabels) {
  if (mineLabels.includes(seatLabel(seat))) return 'mine'
  if (seat.status !== 'FREE') return seat.status
  return selectedIds.includes(seat.id) ? 'selected' : 'FREE'
}

/** Whether to skip the 3D hall: no graphics card, or a very small device. Hall3D measures the rest. */
export function isWeakDevice() {
  if (navigator.hardwareConcurrency <= 2 || navigator.deviceMemory <= 2) return true
  const gl = document.createElement('canvas').getContext('webgl2', { failIfMajorPerformanceCaveat: true })
  gl?.getExtension('WEBGL_lose_context')?.loseContext()
  return !gl
}
