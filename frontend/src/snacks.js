import { t } from 'i18next'
import { comma, stored } from './i18n.js'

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

/** "Salted popcorn × 2, Soft drink (free)". The name first, so that it reads well from right to left too. */
export const snackNames = (snacks) =>
  snacks.map(({ name, quantity, points }) => `${stored(name)}${quantity > 1 ? ` × ${quantity}` : ''}${points ? ` ${t('(free)')}` : ''}`).join(comma())
