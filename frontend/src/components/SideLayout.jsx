import { t } from 'i18next'
import { useLayoutEffect, useState, ViewTransition } from 'react'
import { Link, NavLink } from 'react-router'
import { ErrorBoundary } from '../pages/Errors.jsx'
import Breadcrumbs from './Breadcrumbs.jsx'
import { Button } from './Button.jsx'
import { Brand, Drawer } from './Header.jsx'
import Icon from './Icon.jsx'
import LogoutButton from './LogoutButton.jsx'
import Preferences from './Preferences.jsx'

/**
 * An area with a sidebar that can be made narrow, or a drawer on phones. links are [address under base, name to translate, icon],
 * badges {address: [number, what it counts]}. top is shown above the links, className goes to the main part.
 */
export default function SideLayout({ base, label, links, badges, section, top, trail, page, className, children }) {
  const key = `${base.slice(1)}-sidebar`
  const [narrow, setNarrow] = useState(() => localStorage.getItem(key) === 'narrow')
  const [open, setOpen] = useState(false)
  useLayoutEffect(() => { window.scrollTo({ top: 0, behavior: 'instant' }) }, [section])

  function toggle() {
    localStorage.setItem(key, narrow ? 'wide' : 'narrow')
    setNarrow(!narrow)
  }

  const nav = (
    <>
      {top}
      <nav className="admin-links" aria-label={label}>
        {links.map(([to, name, icon]) => {
          const [count, what] = badges[to] ?? []
          return (
            <NavLink key={to} to={`${base}/${to}`} title={t(name)} className={to === section ? 'active' : ''} aria-current={to === section ? 'page' : undefined}>
              <Icon name={icon} /><span>{t(name)}</span>
              {count > 0 && <strong className="badge">{count}<span className="sr-only"> {what}</span></strong>}
            </NavLink>
          )
        })}
        <hr />
        <Link to="/" title={t('Back to the website')}><Icon name="back" /><span>{t('Back to the website')}</span></Link>
        <LogoutButton />
      </nav>
    </>
  )
  return (
    <div className={`admin ${narrow ? 'is-narrow' : ''} ${base === '/me' ? 'is-member' : ''}`}>
      <aside className="admin-side">
        <div className="admin-brand">
          <Brand />
          <Button className="round plain" aria-expanded={!narrow} aria-label={narrow ? t('Widen the sidebar') : t('Collapse the sidebar')} onClick={toggle}><Icon name="collapse" /></Button>
        </div>
        {nav}
        <Preferences />
      </aside>
      <header className="admin-top">
        <Brand />
        <Preferences />
        <Button className="round plain" aria-label={`${t('Menu')}: ${label}`} aria-haspopup="dialog" onClick={() => setOpen(true)}><Icon name="menu" /></Button>
        {open && <Drawer onClose={() => setOpen(false)}>{nav}</Drawer>}
      </header>
      <main id="main" tabIndex={-1} className={className}>
        <Breadcrumbs trail={trail} page={page} />
        <ViewTransition key={section} enter="page" exit="page" default="none">
          <div className="side-page"><ErrorBoundary>{children}</ErrorBoundary></div>
        </ViewTransition>
      </main>
    </div>
  )
}
