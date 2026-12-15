import { Link } from 'react-router'
import Status, { Empty, Skeleton } from '../../components/Status.jsx'
import { ButtonLink } from '../../components/Button.jsx'
import { formatTime, price } from '../../format.js'
import { useFetch } from '../../hooks.js'

const percent = (sold, capacity) => (capacity ? Math.round((sold / capacity) * 100) : 0)
const sum = (showings, key) => showings.reduce((total, showing) => total + showing[key], 0)

export default function Dashboard() {
  const today = useFetch('/admin/dashboard', 30_000)
  const requests = useFetch('/admin/hall-requests')
  const waiting = requests.data?.filter((request) => request.status === 'PENDING').length
  if (!today.data) return <><h1>Today</h1><Status of={today}><Skeleton className="skeleton-row" lines={4} /></Status></>

  const { sales, bookings, showings } = today.data
  const sold = sum(showings, 'soldSeats')
  const capacity = sum(showings, 'capacity')
  return (
    <>
      <h1>Today</h1>
      {today.error && <p className="notice error" role="alert">These numbers may be out of date. {today.error.message}</p>}
      <dl className="figures">
        <div>
          <dt>Sales today</dt>
          <dd className="display">{price(sales)}</dd>
          <dd>{bookings === 1 ? '1 booking paid' : `${bookings} bookings paid`}</dd>
        </div>
        <div>
          <dt>Seats filled today</dt>
          <dd className="display">{percent(sold, capacity)}%</dd>
          <dd>{sold} of {capacity} seats, {showings.length === 1 ? '1 showing' : `${showings.length} showings`}</dd>
        </div>
        <div>
          <dt>Hall requests waiting</dt>
          <dd className="display">{waiting ?? '–'}</dd>
          <dd><Link to="/admin/requests">{waiting ? 'Answer them' : 'See all requests'}</Link></dd>
        </div>
      </dl>
      <section aria-labelledby="showings-today">
        <h2 id="showings-today">Showings today</h2>
        {showings.length === 0 ? (
          <Empty icon="clock" title="Nothing is showing today" action={<ButtonLink className="primary" to="/admin/showtimes">Plan a showtime</ButtonLink>} />
        ) : (
          <ul className="occupancy">
            {showings.map((showing) => (
              <li key={showing.showtimeId}>
                <strong className="display">{formatTime(showing.startsAt)}</strong>
                <div><h3>{showing.movieTitle}</h3><p className="quiet">{showing.hallName}</p></div>
                <progress max={showing.capacity} value={showing.soldSeats} aria-label={`Seats sold for ${showing.movieTitle}, ${formatTime(showing.startsAt)}`} />
                <p>{showing.soldSeats} of {showing.capacity} sold</p>
              </li>
            ))}
          </ul>
        )}
      </section>
    </>
  )
}
