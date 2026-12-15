import { Link } from 'react-router'
import Status from '../components/Status.jsx'
import { formatDay, formatTime } from '../format.js'
import { useFetch } from '../hooks.js'

const MONTH = new Intl.DateTimeFormat('en-GB', { month: 'long' })

export default function Events() {
  const events = useFetch('/events')
  return (
    <div className="page">
      <title>Events | CinemaKo</title>
      <h1 className="display">Events</h1>
      <Status of={events} />
      {events.data?.length === 0 && (
        <p>Nothing planned right now. You can <Link to="/private-hire">hire a hall</Link> for an event of your own.</p>
      )}
      <ul className="events">
        {events.data?.map((event) => (
          <li key={event.id}>
            <p className="event-date" aria-hidden="true"><strong className="display">{new Date(event.startsAt).getDate()}</strong>{MONTH.format(new Date(event.startsAt))}</p>
            <div>
              <h2>{event.title}</h2>
              <p className="gold">{formatDay(event.startsAt)} at {formatTime(event.startsAt)}{event.hallName && `, ${event.hallName}`}</p>
              <p>{event.description}</p>
            </div>
            {event.imageUrl && <div className="backdrop"><img src={event.imageUrl} alt="" loading="lazy" /></div>}
          </li>
        ))}
      </ul>
    </div>
  )
}
