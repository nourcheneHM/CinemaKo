import { useState } from 'react'
import { formatShort, price, STATUS_NAMES } from '../format.js'
import { useFetch } from '../hooks.js'
import { Poster } from './Artwork.jsx'
import { Button, ButtonLink } from './Button.jsx'
import Status, { Empty, Skeleton } from './Status.jsx'
import Ticket from './Ticket.jsx'

export default function BookingList() {
  const bookings = useFetch('/me/bookings')
  const movies = useFetch('/movies')
  const [openId, setOpenId] = useState(null)
  return (
    <>
      <Status of={bookings} loading="Loading your bookings…"><Skeleton className="skeleton-booking" lines={3} /></Status>
      {bookings.data?.length === 0 && (
        <Empty icon="ticket" title="No bookings yet" action={<ButtonLink className="primary" to="/movies">See what’s showing</ButtonLink>}>
          Your tickets appear here as soon as you book.
        </Empty>
      )}
      <ul className="bookings">
        {bookings.data?.map((booking) => (
          <li key={booking.id}>
            <div className="booking-line">
              <Poster movie={movies.data?.find((movie) => movie.id === booking.movieId) ?? { title: booking.movieTitle }} />
              <div>
                <h2 className="display">{booking.movieTitle}</h2>
                <p>{formatShort(booking.startsAt)}, {booking.hallName}</p>
                {booking.seats.length > 0 && <p>{booking.seats.length === 1 ? 'Seat' : 'Seats'} {booking.seats.map((s) => s.label).join(', ')}</p>}
              </div>
              <p className={`status ${booking.status}`}>{STATUS_NAMES[booking.status]}{booking.ticketUsedAt && ', ticket used'}</p>
              <p>{price(booking.total)}</p>
              {booking.status === 'HELD' && <ButtonLink to={`/checkout/${booking.id}`}>Finish payment</ButtonLink>}
              {booking.status === 'PAID' && (
                <Button aria-expanded={openId === booking.id}
                  onClick={() => setOpenId(openId === booking.id ? null : booking.id)}>
                  {openId === booking.id ? 'Hide ticket' : 'Show ticket'}
                </Button>
              )}
            </div>
            {openId === booking.id && <Ticket booking={booking} />}
          </li>
        ))}
      </ul>
    </>
  )
}
