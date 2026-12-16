import { mark } from './i18n.js'

/** The pages of the member area as [address under /me, name, icon]. Also the account menu of the website. */
export const MEMBER_LINKS = [
  ['week', mark('My week'), 'calendar'],
  ['tickets', mark('Tickets'), 'ticket'],
  ['watchlist', mark('Watchlist'), 'heart'],
  ['films', mark('Films I’ve seen'), 'film'],
  ['rewards', mark('Rewards'), 'gift'],
  ['hire', mark('Private hire'), 'hall'],
  ['settings', mark('Settings'), 'settings'],
]
