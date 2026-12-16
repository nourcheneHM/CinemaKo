import { t } from 'i18next'
import { AnimatePresence, motion } from 'motion/react'
import { NavLink, useLocation } from 'react-router'
import { useScrolled } from '../hooks.js'
import { mark } from '../i18n.js'
import Icon from './Icon.jsx'

const TABS = [[mark('Home'), '/', 'home'], [mark('Movies'), '/movies', 'film'], [mark('My week'), '/me/week', 'calendar'], [mark('Tickets'), '/me/tickets', 'ticket'], [mark('Me'), '/me/rewards', 'user']]

/** The main places, under the thumb. Only on phones. */
export default function TabBar() {
  const { pathname } = useLocation()
  // Me stands for the whole member area, except for the two pages that have a tab of their own
  const isMe = pathname.startsWith('/me/') && !['/me/week', '/me/tickets'].includes(pathname)
  return (
    <nav className="tab-bar" aria-label={t('Quick links')}>
      {TABS.map(([name, to, icon]) => (
        <NavLink key={to} to={to} end={to === '/'} className={({ isActive }) => (isActive || (name === 'Me' && isMe) ? 'active' : '')}><Icon name={icon} />{t(name)}</NavLink>
      ))}
    </nav>
  )
}

export function BackToTop() {
  const far = useScrolled(900)
  return (
    <AnimatePresence>
      {far && (
        <motion.button type="button" className="button round back-to-top" aria-label={t('Back to the top')}
          initial={{ opacity: 0, scale: 0.6 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0, scale: 0.6 }} whileTap={{ scale: 0.92 }}
          onClick={() => { window.scrollTo({ top: 0 }); document.getElementById('main').focus({ preventScroll: true }) }}>
          <Icon name="up" />
        </motion.button>
      )}
    </AnimatePresence>
  )
}
