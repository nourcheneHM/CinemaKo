let toasts = []
let lastId = 0
const listeners = new Set()

function set(next) {
  toasts = next
  listeners.forEach((listener) => listener())
}

/** A short message that something worked. Errors belong next to the form or button that caused them. */
export function toast(text) {
  if (toasts.some((other) => other.text === text)) return
  const id = ++lastId
  set([...toasts, { id, text }])
  setTimeout(() => dismiss(id), 6000)
}

export const dismiss = (id) => set(toasts.filter((other) => other.id !== id))
export const getToasts = () => toasts
export function subscribeToasts(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}
