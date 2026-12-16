import Breadcrumbs from '../components/Breadcrumbs.jsx'
import { ButtonLink } from '../components/Button.jsx'
import Status, { Empty, Skeleton } from '../components/Status.jsx'
import { formatDay, formatTime, price } from '../format.js'
import { useFetch } from '../hooks.js'

const MONTH = new Intl.DateTimeFormat('en-GB', { month: 'long' })

export default function Events() {
  const events = useFetch('/events')
  return (
    <div className="page">
      <title>Events | CinemaKo</title>
      <Breadcrumbs page="Events" />
      <h1 className="display">Events</h1>
      <Status of={events} loading="Loading the events…"><Skeleton className="skeleton-booking" lines={3} /></Status>
      {events.data?.length === 0 && (
        <Empty icon="calendar" title="Nothing planned right now" action={<ButtonLink className="primary" to="/private-hire">Hire a hall</ButtonLink>}>
          You could be next: hire a hall for an event of your own.
        </Empty>
      )}
      <ul className="events">
        {events.data?.map((event) => (
          <li key={event.id}>
            <p className="event-date" aria-hidden="true"><strong className="display">{new Date(event.startsAt).getDate()}</strong>{MONTH.format(new Date(event.startsAt))}</p>
            <div>
              <h2>{event.title}</h2>
              <p className="gold">{formatDay(event.startsAt)} at {formatTime(event.startsAt)}{event.hallName && `, ${event.hallName}`}</p>
              <p>{event.description}</p>
              {event.showtimeId && (
                <p className="event-book">
                  <ButtonLink className="primary" aria-label={`Choose seats for ${event.title}`} to={`/movies/${event.movieId}/showtimes/${event.showtimeId}`}>Choose seats</ButtonLink>
                  <span className="quiet">{price(event.basePrice)} standard</span>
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
