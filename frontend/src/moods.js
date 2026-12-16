import { mark } from './i18n.js'

/** The moods an admin can give a film, with the icon of their button. The server knows the same names (Mood.java). */
export const MOODS = {
  DATE_NIGHT: [mark('Date night'), 'heart'],
  FAMILY: [mark('With the family'), 'family'],
  THRILL: [mark('A thrill'), 'bolt'],
  LAUGH: [mark('A good laugh'), 'laugh'],
  CRY: [mark('A good cry'), 'tear'],
}

/** The programme with only the films for this mood. No mood, or one that doesn't exist, keeps them all. */
export function byMood(programme, mood) {
  if (!programme || !Object.hasOwn(MOODS, mood ?? '')) return programme
  const fits = (film) => film.moods?.includes(mood)
  return { nowShowing: programme.nowShowing.filter(fits), comingSoon: programme.comingSoon.filter(fits) }
}
