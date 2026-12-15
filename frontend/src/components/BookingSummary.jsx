import { formatDay, formatTime, price } from '../format.js'
import { TYPE_NAMES } from '../seats.js'

export default function BookingSummary({ booking }) {
  return (
    <div className="summary">
      <h2 className="film-title">{booking.movieTitle}</h2>
      <p>{formatDay(booking.startsAt)} at {formatTime(booking.startsAt)}, {booking.hallName}</p>
      <ul className="seat-list">
        {booking.seats.map((seat) => (
          <li key={seat.label}><strong>{seat.label}</strong><span>{TYPE_NAMES[seat.type]}</span><span>{price(seat.price)}</span></li>
        ))}
      </ul>
      <p className="total"><span>Total</span> <strong>{price(booking.total)}</strong></p>
    </div>
  )
}
