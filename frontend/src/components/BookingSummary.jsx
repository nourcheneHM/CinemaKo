import { formatDay, formatTime, price } from '../format.js'
import { useFetch } from '../hooks.js'
import { TYPE_NAMES } from '../seats.js'
import { Poster } from './Artwork.jsx'

/** What is being booked: poster, film, day, time and hall. */
export function Showing({ movie, title, startsAt, hallName }) {
  return (
    <div className="showing">
      {movie ? <Poster movie={movie} /> : <div className="poster skeleton" />}
      <div>
        <h2 className="display">{title}</h2>
        {startsAt && <p>{formatDay(startsAt)}<br />{formatTime(startsAt)}, {hallName}</p>}
      </div>
    </div>
  )
}

export default function BookingSummary({ booking }) {
  const movie = useFetch(`/movies/${booking.movieId}`)
  return (
    <div className="summary">
      <Showing movie={movie.data} title={booking.movieTitle} startsAt={booking.startsAt} hallName={booking.hallName} />
      <ul className="seat-list">
        {booking.seats.map((seat) => (
          <li key={seat.label}><strong>{seat.label}</strong><span>{TYPE_NAMES[seat.type]}</span><span>{price(seat.price)}</span></li>
        ))}
        {booking.snacks.map((snack, i) => (
          <li key={i}><strong>{snack.quantity} x</strong><span>{snack.name}</span><span>{snack.points ? `${snack.points} points` : price(snack.total)}</span></li>
        ))}
      </ul>
      <p className="total"><span>Total</span> <strong>{price(booking.total)}</strong></p>
    </div>
  )
}
