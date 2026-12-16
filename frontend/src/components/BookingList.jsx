import { useState } from 'react'
import { splitBookings } from '../diary.js'
import { formatShort, price, STATUS_NAMES } from '../format.js'
import { useFetch } from '../hooks.js'
import { Poster } from './Artwork.jsx'
import { Button, ButtonLink } from './Button.jsx'
import Status, { Empty, Skeleton } from './Status.jsx'
import Ticket from './Ticket.jsx'

export default function BookingList({ bookings }) {
  const movies = useFetch('/movies')
  const [now] = useState(() => new Date())
  const { upcoming, past } = splitBookings(bookings.data ?? [], now)
  const list = (items) => (
    <ul className="bookings">
      {items.map((booking) => (
        <Booking key={booking.id} booking={booking} movie={movies.data?.find((movie) => movie.id === booking.movieId) ?? { title: booking.movieTitle }} />
      ))}
    </ul>
  )
  if (!bookings.data) return <Status of={bookings} loading="Loading your tickets…"><Skeleton className="skeleton-booking" lines={3} /></Status>
  return (
    <>
      <section aria-labelledby="upcoming">
        <h2 id="upcoming">Upcoming</h2>
        {upcoming.length > 0 ? list(upcoming) : (
          <Empty icon="ticket" title={past.length ? 'No film planned' : 'No tickets yet'} action={<ButtonLink className="primary" to="/movies">See what’s showing</ButtonLink>}>
            Your tickets appear here as soon as you book.
          </Empty>
        )}
      </section>
      {past.length > 0 && <section aria-labelledby="past"><h2 id="past">Past and cancelled</h2>{list(past)}</section>}
    </>
  )
}

function Booking({ booking, movie }) {
  const [isOpen, setIsOpen] = useState(false)
  return (
    <li>
      <div className="booking-line">
        <Poster movie={movie} />
        <div>
          <h3 className="display">{booking.movieTitle}</h3>
          <p>{formatShort(booking.startsAt)}, {booking.hallName}</p>
          {booking.seats.length > 0 && <p>{booking.seats.length === 1 ? 'Seat' : 'Seats'} {booking.seats.map((s) => s.label).join(', ')}</p>}
        </div>
        <p className={`status ${booking.status}`}>{STATUS_NAMES[booking.status]}{booking.ticketUsedAt && ', ticket used'}</p>
        <p>{price(booking.total)}</p>
        {booking.status === 'HELD' && <ButtonLink to={`/checkout/${booking.id}`}>Finish payment</ButtonLink>}
        {booking.status === 'PAID' && (
          <Button aria-expanded={isOpen} onClick={() => setIsOpen(!isOpen)}>
            {isOpen ? 'Hide ticket' : 'Show ticket'}
          </Button>
        )}
      </div>
      {isOpen && <Ticket booking={booking} />}
    </li>
  )
}
