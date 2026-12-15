export const MAX_SEATS = 10

export const TYPE_NAMES = { STANDARD: 'Standard', VIP: 'VIP', COUPLE: 'Couple', WHEELCHAIR: 'Wheelchair space' }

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
