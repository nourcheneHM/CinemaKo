import { t } from 'i18next'
import { Link } from 'react-router'
import Status, { Empty, Skeleton } from '../../components/Status.jsx'
import { ButtonLink } from '../../components/Button.jsx'
import { formatTime, percent, price } from '../../format.js'
import { useFetch } from '../../hooks.js'
import { comma } from '../../i18n.js'

const sum = (showings, key) => showings.reduce((total, showing) => total + showing[key], 0)

export default function Dashboard({ requests }) {
  const today = useFetch('/admin/dashboard', 30_000)
  const waiting = requests.data?.filter((request) => request.status === 'PENDING').length
  if (!today.data) return <><h1>{t('Today')}</h1><Status of={today}><Skeleton className="skeleton-row" lines={4} /></Status></>

  const { sales, bookings, showings } = today.data
  const sold = sum(showings, 'soldSeats')
  const capacity = sum(showings, 'capacity')
  return (
    <>
      <h1>{t('Today')}</h1>
      {today.error && <p className="notice error" role="alert">{t('These numbers may be out of date.')} {today.error.message}</p>}
      <dl className="figures">
        <div>
          <dt>{t('Sales today')}</dt>
          <dd className="display">{price(sales)}</dd>
          <dd>{t('{{count}} bookings paid', { count: bookings })}</dd>
        </div>
        <div>
          <dt>{t('Seats filled today')}</dt>
          <dd className="display">{percent(sold, capacity)}%</dd>
          <dd>{t('{{sold}} of {{capacity}} seats', { sold, capacity })}{comma()}{t('{{count}} showings', { count: showings.length })}</dd>
        </div>
        <div>
          <dt>{t('Hall requests waiting')}</dt>
          <dd className="display">{waiting ?? '–'}</dd>
          <dd><Link to="/admin/requests">{waiting ? t('Answer them') : t('See all requests')}</Link></dd>
        </div>
      </dl>
      <section aria-labelledby="showings-today">
        <h2 id="showings-today">{t('Showings today')}</h2>
        {showings.length === 0 ? (
          <Empty icon="clock" title={t('Nothing is showing today')} action={<ButtonLink className="primary" to="/admin/showtimes">{t('Plan a showtime')}</ButtonLink>} />
        ) : (
          <ul className="occupancy">
            {showings.map((showing) => (
              <li key={showing.showtimeId}>
                <strong className="display">{formatTime(showing.startsAt)}</strong>
                <div><h3>{showing.movieTitle}</h3><p className="quiet">{showing.hallName}</p></div>
                <progress max={showing.capacity} value={showing.soldSeats} aria-label={t('Seats sold for {{title}}, {{time}}', { title: showing.movieTitle, time: formatTime(showing.startsAt) })} />
                <p>{t('{{sold}} of {{capacity}} sold', { sold: showing.soldSeats, capacity: showing.capacity })}</p>
              </li>
            ))}
          </ul>
        )}
      </section>
    </>
  )
}
