import { t } from 'i18next'
import { useEffect } from 'react'
import { Navigate, useParams } from 'react-router'
import { ButtonLink } from '../../components/Button.jsx'
import SideLayout from '../../components/SideLayout.jsx'
import { Empty } from '../../components/Status.jsx'
import { useFetch, useUser } from '../../hooks.js'
import { mark } from '../../i18n.js'
import { toast } from '../../toast.js'
import Analytics from './Analytics.jsx'
import Dashboard from './Dashboard.jsx'
import Schedule from './Schedule.jsx'
import { Bookings, Events, Movies, Requests, Reviews, Showtimes, Snacks, Tickets } from './Sections.jsx'

const SECTIONS = {
  dashboard: [mark('Dashboard'), 'dashboard', Dashboard],
  analytics: [mark('Analytics'), 'chart', Analytics],
  schedule: [mark('Schedule'), 'calendar', Schedule],
  movies: [mark('Movies'), 'film', Movies],
  showtimes: [mark('Showtimes'), 'clock', Showtimes],
  events: [mark('Events'), 'ticket', Events],
  snacks: [mark('Snacks'), 'snack', Snacks],
  reviews: [mark('Reviews'), 'star', Reviews],
  requests: [mark('Hall requests'), 'hall', Requests],
  tickets: [mark('Scan tickets'), 'scan', Tickets],
  bookings: [mark('Bookings'), 'list', Bookings],
}

/** Hiding this from others is only a courtesy: the server checks the role on every admin request. */
export default function Admin() {
  const isAdmin = useUser()?.isAdmin
  useEffect(() => {
    if (!isAdmin) toast(t('That page is for staff.'))
  }, [isAdmin])
  return isAdmin ? <AdminLayout /> : <Navigate to="/" replace />
}

function AdminLayout() {
  const { section = 'dashboard' } = useParams()
  const requests = useFetch('/admin/hall-requests', 30_000)
  const waiting = requests.data?.filter((request) => request.status === 'PENDING').length
  const [title = mark('Not found'), , Section] = Object.hasOwn(SECTIONS, section) ? SECTIONS[section] : []
  const name = t(title)
  return (
    <SideLayout base="/admin" label={t('Admin')} className="admin-main" section={section} trail={[[mark('Admin'), '/admin']]} page={name}
      links={Object.entries(SECTIONS).map(([key, [linkName, icon]]) => [key, linkName, icon])} badges={{ requests: [waiting, t('waiting for an answer')] }}>
      <title>{`${name} | CinemaKo`}</title>
      {Section ? <Section requests={requests} /> : (
        <Empty icon="search" title={t('This admin page doesn’t exist')} action={<ButtonLink className="primary" to="/admin">{t('Go to the dashboard')}</ButtonLink>} />
      )}
    </SideLayout>
  )
}
