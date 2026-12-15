import { useState } from 'react'
import { Link } from 'react-router'
import Status from '../components/Status.jsx'
import Ticket from '../components/Ticket.jsx'
import { formatShort, price } from '../format.js'
import { useFetch } from '../hooks.js'

const STATUS_NAMES = { HELD: 'Waiting for payment', PAID: 'Paid', CANCELLED: 'Not completed', REFUNDED: 'Refunded' }

export default function Bookings() {
  const bookings = useFetch('/me/bookings')
  const [openId, setOpenId] = useState(null)
  return (
    <div className="page">
      <title>My bookings | CinemaKo</title>
      <h1>My bookings</h1>
      <Status of={bookings} />
      {bookings.data?.length === 0 && <p>You haven’t booked anything yet. <Link to="/">See what’s showing</Link></p>}
      <ul className="bookings">
        {bookings.data?.map((booking) => (
          <li key={booking.id}>
            <div className="booking-line">
              <div>
                <h2 className="film-title">{booking.movieTitle}</h2>
                <p>{formatShort(booking.startsAt)}, {booking.hallName}</p>
                {booking.seats.length > 0 && <p>{booking.seats.length === 1 ? 'Seat' : 'Seats'} {booking.seats.map((s) => s.label).join(', ')}</p>}
              </div>
              <p className={`status ${booking.status}`}>{STATUS_NAMES[booking.status]}{booking.ticketUsedAt && ', ticket used'}</p>
              <p>{price(booking.total)}</p>
              {booking.status === 'HELD' && <Link className="button" to={`/checkout/${booking.id}`}>Finish payment</Link>}
              {booking.status === 'PAID' && (
                <button type="button" aria-expanded={openId === booking.id}
                  onClick={() => setOpenId(openId === booking.id ? null : booking.id)}>
                  {openId === booking.id ? 'Hide ticket' : 'Show ticket'}
                </button>
              )}
            </div>
            {openId === booking.id && <Ticket booking={booking} />}
          </li>
        ))}
      </ul>
    </div>
  )
}
