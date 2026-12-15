import { Link } from 'react-router'
import Status from '../components/Status.jsx'
import { formatDay, formatTime } from '../format.js'
import { useFetch } from '../hooks.js'

export default function Events() {
  const events = useFetch('/events')
  return (
    <div className="page">
      <title>Events | CinemaKo</title>
      <h1>Events</h1>
      <Status of={events} />
      {events.data?.length === 0 && (
        <p>Nothing planned right now. You can <Link to="/private-hire">hire a hall</Link> for an event of your own.</p>
      )}
      <ul className="events">
        {events.data?.map((event) => (
          <li key={event.id}>
            {event.imageUrl && <div className="still"><img src={event.imageUrl} alt="" /></div>}
            <div>
              <h2>{event.title}</h2>
              <p className="quiet">{formatDay(event.startsAt)} at {formatTime(event.startsAt)}{event.hallName && `, ${event.hallName}`}</p>
              <p>{event.description}</p>
            </div>
          </li>
        ))}
      </ul>
    </div>
  )
}
