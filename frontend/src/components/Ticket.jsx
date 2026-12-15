import { useEffect, useState } from 'react'
import { formatDay, formatTime } from '../format.js'
import { useFetch } from '../hooks.js'
import Status from './Status.jsx'

/** The QR needs the login header, so it is fetched and shown from a blob URL. */
export default function Ticket({ booking }) {
  const image = useFetch(`/bookings/${booking.id}/ticket`)
  const [url, setUrl] = useState(null)

  useEffect(() => {
    if (!image.data) return
    const next = URL.createObjectURL(image.data)
    // oxlint-disable-next-line react/set-state-in-effect -- the URL must be created and revoked together
    setUrl(next)
    return () => URL.revokeObjectURL(next)
  }, [image.data])

  const seats = booking.seats.map((seat) => seat.label).join(', ')
  return (
    <section className="ticket" aria-label={`Ticket for ${booking.movieTitle}`}>
      <div className="ticket-text">
        <h2 className="film-title">{booking.movieTitle}</h2>
        <dl>
          <div><dt>Day</dt><dd>{formatDay(booking.startsAt)}</dd></div>
          <div><dt>Time</dt><dd>{formatTime(booking.startsAt)}</dd></div>
          <div><dt>Hall</dt><dd>{booking.hallName}</dd></div>
          <div><dt>{booking.seats.length === 1 ? 'Seat' : 'Seats'}</dt><dd>{seats}</dd></div>
        </dl>
        <p>One code for everyone on this booking. Arrive together and show it once at the door.</p>
      </div>
      <div className="ticket-code">
        <Status of={image} loading="Loading your code…" />
        {url && <img src={url} width="240" height="240" alt="Ticket QR code" />}
        {url && <a href={url} download={`cinemako-ticket-${booking.id}.png`}>Save the code</a>}
      </div>
    </section>
  )
}
