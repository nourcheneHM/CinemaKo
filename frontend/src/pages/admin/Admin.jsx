import { useEffect, useState } from 'react'
import { Navigate, NavLink, useParams } from 'react-router'
import Breadcrumbs from '../../components/Breadcrumbs.jsx'
import { Button, ButtonLink } from '../../components/Button.jsx'
import { Brand, Drawer } from '../../components/Header.jsx'
import Icon from '../../components/Icon.jsx'
import LogoutButton from '../../components/LogoutButton.jsx'
import { Empty } from '../../components/Status.jsx'
import { useFetch, useUser } from '../../hooks.js'
import { toast } from '../../toast.js'
import { ErrorBoundary } from '../Errors.jsx'
import Analytics from './Analytics.jsx'
import Dashboard from './Dashboard.jsx'
import Schedule from './Schedule.jsx'
import { Bookings, Events, Movies, Requests, Reviews, Showtimes, Snacks, Tickets } from './Sections.jsx'

const SECTIONS = {
  dashboard: ['Dashboard', 'dashboard', Dashboard],
  analytics: ['Analytics', 'chart', Analytics],
  schedule: ['Schedule', 'calendar', Schedule],
  movies: ['Movies', 'film', Movies],
  showtimes: ['Showtimes', 'clock', Showtimes],
  events: ['Events', 'ticket', Events],
  snacks: ['Snacks', 'snack', Snacks],
  reviews: ['Reviews', 'star', Reviews],
  requests: ['Hall requests', 'hall', Requests],
  tickets: ['Scan tickets', 'scan', Tickets],
  bookings: ['Bookings', 'list', Bookings],
}

/** Hiding this from others is only a courtesy: the server checks the role on every admin request. */
export default function Admin() {
  const isAdmin = useUser()?.isAdmin
  useEffect(() => {
    if (!isAdmin) toast('That page is for staff.')
  }, [isAdmin])
  return isAdmin ? <AdminLayout /> : <Navigate to="/" replace />
}

const KEY = 'admin-sidebar'

function AdminLayout() {
  const { section = 'dashboard' } = useParams()
  const [narrow, setNarrow] = useState(() => localStorage.getItem(KEY) === 'narrow')
  const [open, setOpen] = useState(false)
  const requests = useFetch('/admin/hall-requests', 30_000)
  const waiting = requests.data?.filter((request) => request.status === 'PENDING').length
  const [name, , Section] = Object.hasOwn(SECTIONS, section) ? SECTIONS[section] : []

  function toggle() {
    localStorage.setItem(KEY, narrow ? 'wide' : 'narrow')
    setNarrow(!narrow)
  }

  return (
    <div className={`admin ${narrow ? 'is-narrow' : ''}`}>
      <title>{`${name ?? 'Not found'} | CinemaKo admin`}</title>
      <aside className="admin-side">
        <div className="admin-brand">
          <Brand />
          <Button className="round plain" aria-expanded={!narrow} aria-label={narrow ? 'Widen the sidebar' : 'Collapse the sidebar'} onClick={toggle}><Icon name="collapse" /></Button>
        </div>
        <Links waiting={waiting} />
      </aside>
      <header className="admin-top">
        <Brand />
        <Button className="round plain" aria-label="Admin menu" aria-haspopup="dialog" onClick={() => setOpen(true)}><Icon name="menu" /></Button>
        {open && <Drawer onClose={() => setOpen(false)}><Links waiting={waiting} /></Drawer>}
      </header>
      <main id="main" tabIndex={-1} className="admin-main">
        <Breadcrumbs trail={[['Admin', '/admin']]} page={name ?? 'Not found'} />
        <ErrorBoundary key={section}>
          {Section ? <Section requests={requests} /> : (
            <Empty icon="search" title="This admin page doesn’t exist" action={<ButtonLink className="primary" to="/admin">Go to the dashboard</ButtonLink>} />
          )}
        </ErrorBoundary>
      </main>
    </div>
  )
}

/** waiting is how many hall requests need an answer. */
function Links({ waiting }) {
  const { section = 'dashboard' } = useParams()
  return (
    <nav className="admin-links" aria-label="Admin">
      {Object.entries(SECTIONS).map(([key, [name, icon]]) => (
        <NavLink key={key} to={`/admin/${key}`} title={name} className={key === section ? 'active' : ''} aria-current={key === section ? 'page' : undefined}>
          <Icon name={icon} /><span>{name}</span>
          {key === 'requests' && waiting > 0 && <strong className="badge">{waiting}<span className="sr-only"> waiting</span></strong>}
        </NavLink>
      ))}
      <hr />
      <NavLink to="/" title="Back to the website"><Icon name="back" /><span>Back to the website</span></NavLink>
      <LogoutButton />
    </nav>
  )
}
