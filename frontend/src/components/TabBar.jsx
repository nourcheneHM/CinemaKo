import { AnimatePresence, motion } from 'motion/react'
import { NavLink, useLocation } from 'react-router'
import { useScrolled } from '../hooks.js'
import Icon from './Icon.jsx'

const TABS = [['Home', '/', 'home'], ['Movies', '/movies', 'film'], ['Tickets', '/bookings', 'ticket'], ['My week', '/account/calendar', 'calendar'], ['Account', '/account', 'user']]

/** The main places, under the thumb. Only on phones. */
export default function TabBar() {
  // Part of the account, but with a tab of its own
  const isWeek = useLocation().pathname === '/account/calendar'
  return (
    <nav className="tab-bar" aria-label="Quick links">
      {TABS.map(([name, to, icon]) => <NavLink key={to} to={to} end={to === '/' || (to === '/account' && isWeek)}><Icon name={icon} />{name}</NavLink>)}
    </nav>
  )
}

export function BackToTop() {
  const far = useScrolled(900)
  return (
    <AnimatePresence>
      {far && (
        <motion.button type="button" className="button round back-to-top" aria-label="Back to the top"
          initial={{ opacity: 0, scale: 0.6 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0, scale: 0.6 }} whileTap={{ scale: 0.92 }}
          onClick={() => { window.scrollTo({ top: 0 }); document.getElementById('main').focus({ preventScroll: true }) }}>
          <Icon name="up" />
        </motion.button>
      )}
    </AnimatePresence>
  )
}
