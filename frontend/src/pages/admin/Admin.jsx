import { useEffect } from 'react'
import { Navigate, useParams } from 'react-router'
import { ButtonLink } from '../../components/Button.jsx'
import SideLayout from '../../components/SideLayout.jsx'
import { Empty } from '../../components/Status.jsx'
import { useFetch, useUser } from '../../hooks.js'
import { toast } from '../../toast.js'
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

function AdminLayout() {
  const { section = 'dashboard' } = useParams()
  const requests = useFetch('/admin/hall-requests', 30_000)
  const waiting = requests.data?.filter((request) => request.status === 'PENDING').length
  const [name, , Section] = Object.hasOwn(SECTIONS, section) ? SECTIONS[section] : []
  return (
    <SideLayout base="/admin" label="Admin" className="admin-main" section={section} trail={[['Admin', '/admin']]} page={name ?? 'Not found'}
      links={Object.entries(SECTIONS).map(([key, [linkName, icon]]) => [key, linkName, icon])} badges={{ requests: [waiting, 'waiting'] }}>
      <title>{`${name ?? 'Not found'} | CinemaKo admin`}</title>
      {Section ? <Section requests={requests} /> : (
        <Empty icon="search" title="This admin page doesn’t exist" action={<ButtonLink className="primary" to="/admin">Go to the dashboard</ButtonLink>} />
      )}
    </SideLayout>
  )
}
