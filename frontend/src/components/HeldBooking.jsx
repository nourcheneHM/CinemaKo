import { t } from 'i18next'
import { Link } from 'react-router'
import { useFetch, useSecondsLeft } from '../hooks.js'
import { NotFound } from '../pages/Errors.jsx'
import Status from './Status.jsx'

/** Loads a booking and shows children(booking, secondsLeft, reload) while its seats are held; otherwise says what happened. */
export default function HeldBooking({ id, children }) {
  const bookings = useFetch('/me/bookings')
  const booking = bookings.data?.find((b) => b.id === Number(id))
  const secondsLeft = useSecondsLeft(booking?.holdExpiresAt)

  if (!bookings.data) return <div className="page narrow"><Status of={bookings} /></div>
  if (!booking) return <NotFound title={t('We can’t find this booking')} />
  if (booking.status === 'PAID') {
    return <div className="page narrow"><h1>{t('This booking is already paid')}</h1><p><Link to={`/bookings/${id}/success`}>{t('Show the ticket')}</Link></p></div>
  }
  if (booking.status !== 'HELD' || secondsLeft === 0) {
    return (
      <div className="page narrow">
        <h1>{t('These seats are no longer held')}</h1>
        <p><Link to={`/movies/${booking.movieId}/showtimes/${booking.showtimeId}`}>{t('Choose seats again')}</Link></p>
      </div>
    )
  }
  return children(booking, secondsLeft, bookings.reload)
}
