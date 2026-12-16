import { t } from 'i18next'
import { formatDay, formatTime, price } from '../format.js'
import { useFetch } from '../hooks.js'
import { comma, stored } from '../i18n.js'
import { TYPE_NAMES } from '../seats.js'
import { Poster } from './Artwork.jsx'

/** What is being booked: poster, film, day, time and hall. */
export function Showing({ movie, title, startsAt, hallName }) {
  return (
    <div className="showing">
      {movie ? <Poster movie={movie} /> : <div className="poster skeleton" />}
      <div>
        <h2 className="display">{title}</h2>
        {startsAt && <p>{formatDay(startsAt)}<br />{formatTime(startsAt)}{comma()}{hallName}</p>}
      </div>
    </div>
  )
}

export default function BookingSummary({ booking }) {
  const movie = useFetch(`/movies/${booking.movieId}`)
  const { payment } = booking
  return (
    <div className="summary">
      <Showing movie={movie.data} title={booking.movieTitle} startsAt={booking.startsAt} hallName={booking.hallName} />
      <ul className="seat-list">
        {booking.seats.map((seat) => (
          <li key={seat.label}><strong>{seat.label}</strong><span>{t(TYPE_NAMES[seat.type])}</span><span>{price(seat.price)}</span></li>
        ))}
        {booking.snacks.map((snack, i) => (
          <li key={i}><strong>{snack.quantity} ×</strong><span>{stored(snack.name)}</span><span>{snack.points ? t('{{count}} points', { count: snack.points }) : price(snack.total)}</span></li>
        ))}
        {payment.promoDiscount > 0 && <li><strong /><span>{t('Code {{code}}', { code: payment.promoCode })}</span><span>{price(-payment.promoDiscount)}</span></li>}
      </ul>
      <p className="total"><span>{t('Total')}</span> <strong>{price(booking.total)}</strong></p>
      {payment.giftCard > 0 && (
        <ul className="paid-with">
          <li><span>{t('With your gift card')}</span> <span>{price(payment.giftCard)}</span></li>
          <li><span>{t('By card')}</span> <strong>{price(payment.due)}</strong></li>
        </ul>
      )}
    </div>
  )
}
