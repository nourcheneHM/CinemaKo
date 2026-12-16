import { mark } from './i18n.js'

export const MIN_PASSWORD = 10
export const STRENGTH_NAMES = [mark('Too short'), mark('Weak'), mark('Fair'), mark('Good'), mark('Strong')]

/** 0 to 4, an index of STRENGTH_NAMES. Only a hint while typing: the server decides what is allowed. */
export function strength(password) {
  if (password.length < MIN_PASSWORD) return 0
  if (new Set(password).size < 5) return 1
  const kinds = [/[a-z]/, /[A-Z]/, /\d/, /[^a-zA-Z\d]/].filter((kind) => kind.test(password)).length
  return 1 + (password.length >= 12) + (password.length >= 16) + (kinds >= 3)
}
