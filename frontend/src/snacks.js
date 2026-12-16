export const MAX_OF_EACH = 10

/** What the server needs to know about a booking's snacks: {quantities: {snackId: n}, freeSnackId}. */
export function orderOf(booking) {
  const onMenu = booking.snacks.filter((line) => line.snackId != null) // null: deleted from the menu since
  return {
    quantities: Object.fromEntries(onMenu.filter((line) => !line.points).map((line) => [line.snackId, line.quantity])),
    freeSnackId: onMenu.find((line) => line.points)?.snackId ?? null,
  }
}

/** The order with one more (by = 1) or one less (by = -1) of a snack. */
export function changeQuantity(order, snackId, by) {
  const { [snackId]: current = 0, ...others } = order.quantities
  const quantity = Math.min(MAX_OF_EACH, Math.max(0, current + by))
  return { ...order, quantities: quantity ? { ...others, [snackId]: quantity } : others }
}

/** "2 x Salted popcorn, Soft drink (free)" */
export const snackNames = (snacks) =>
  snacks.map(({ name, quantity, points }) => `${quantity > 1 ? `${quantity} x ` : ''}${name}${points ? ' (free)' : ''}`).join(', ')
