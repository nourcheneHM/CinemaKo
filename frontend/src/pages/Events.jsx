import { t } from 'i18next'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import { ButtonLink } from '../components/Button.jsx'
import Status, { Empty, Skeleton } from '../components/Status.jsx'
import { dateFormat, formatDay, formatTime, price } from '../format.js'
import { useFetch } from '../hooks.js'
import { comma } from '../i18n.js'

export default function Events() {
  const events = useFetch('/events')
  return (
    <div className="page">
      <title>{`${t('Events')} | CinemaKo`}</title>
      <Breadcrumbs page={t('Events')} />
      <h1 className="display">{t('Events')}</h1>
      <Status of={events} loading={t('Loading the events…')}><Skeleton className="skeleton-booking" lines={3} /></Status>
      {events.data?.length === 0 && (
        <Empty icon="calendar" title={t('Nothing planned right now')} action={<ButtonLink className="primary" to="/private-hire">{t('Hire a hall')}</ButtonLink>}>
          {t('You could be next: hire a hall for an event of your own.')}
        </Empty>
      )}
      <ul className="events">
        {events.data?.map((event) => (
          <li key={event.id}>
            <p className="event-date" aria-hidden="true"><strong className="display">{new Date(event.startsAt).getDate()}</strong>{dateFormat({ month: 'long' }).format(new Date(event.startsAt))}</p>
            <div>
              <h2>{event.title}</h2>
              <p className="gold">{t('{{day}} at {{time}}', { day: formatDay(event.startsAt), time: formatTime(event.startsAt) })}{event.hallName && `${comma()}${event.hallName}`}</p>
              <p>{event.description}</p>
              {event.showtimeId && (
                <p className="event-book">
                  <ButtonLink className="primary" aria-label={t('Choose seats for {{title}}', { title: event.title })} to={`/movies/${event.movieId}/showtimes/${event.showtimeId}`}>{t('Choose seats')}</ButtonLink>
                  <span className="quiet">{t('{{price}} standard', { price: price(event.basePrice) })}</span>
                </p>
              )}
            </div>
            {event.imageUrl && <div className="backdrop"><img src={event.imageUrl} alt="" loading="lazy" /></div>}
          </li>
        ))}
      </ul>
    </div>
  )
}
