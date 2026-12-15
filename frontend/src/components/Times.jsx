import { Link } from 'react-router'
import { formatTime, price } from '../format.js'

/** Showtimes as links to the seat picker. withPrice adds the price of a standard seat. */
export default function Times({ movieId, showtimes, withPrice }) {
  return (
    <ul className="times">
      {showtimes.map((showtime) => (
        <li key={showtime.id}>
          <Link to={`/movies/${movieId}/showtimes/${showtime.id}`}>
            <strong>{formatTime(showtime.startsAt)}</strong> {showtime.hallName}
            {withPrice && <small>{price(showtime.basePrice)}</small>}
          </Link>
        </li>
      ))}
    </ul>
  )
}
