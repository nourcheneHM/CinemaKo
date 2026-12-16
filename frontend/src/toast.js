let toasts = []
let lastId = 0
const listeners = new Set()

function set(next) {
  toasts = next
  listeners.forEach((listener) => listener())
}

/**
 * A short message that something worked. Errors belong next to the form or button that caused them. action is an
 * optional button, {name, run}. The same message again replaces the first one, so that its button is the latest.
 */
export function toast(text, action) {
  const id = ++lastId
  set([...toasts.filter((other) => other.text !== text), { id, text, action }])
  setTimeout(() => dismiss(id), action ? 10_000 : 6000)
}

export const dismiss = (id) => set(toasts.filter((other) => other.id !== id))
export const getToasts = () => toasts
export function subscribeToasts(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}
