import { Link, useNavigate, useParams } from 'react-router'
import { api } from '../api.js'
import { Button } from '../components/Button.jsx'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import BookingSummary from '../components/BookingSummary.jsx'
import Countdown from '../components/Countdown.jsx'
import Status from '../components/Status.jsx'
import Stepper from '../components/Stepper.jsx'
import { useAction, useFetch, useSecondsLeft } from '../hooks.js'
import { toast } from '../toast.js'
import { NotFound } from './Errors.jsx'

/** The last step before Stripe, and where Stripe sends people who cancel. */
export default function Checkout() {
  const { bookingId } = useParams()
  const navigate = useNavigate()
  const bookings = useFetch('/me/bookings')
  const booking = bookings.data?.find((b) => b.id === Number(bookingId))
  const secondsLeft = useSecondsLeft(booking?.holdExpiresAt)

  const pay = useAction(async () => {
    const { url } = await api(`/bookings/${bookingId}/checkout`, { method: 'POST' })
    window.location.assign(url)
  })
  const release = useAction(async () => {
    await api(`/showtimes/${booking.showtimeId}/holds/${bookingId}`, { method: 'DELETE' })
    toast('Your seats are released.')
    navigate(`/movies/${booking.movieId}/showtimes/${booking.showtimeId}`)
  })

  if (!bookings.data) return <div className="page narrow"><Status of={bookings} /></div>
  if (!booking) return <NotFound what="booking" />
  if (booking.status === 'PAID') {
    return <div className="page narrow"><h1>This booking is already paid</h1><p><Link to={`/bookings/${bookingId}/success`}>Show the ticket</Link></p></div>
  }
  if (booking.status !== 'HELD' || secondsLeft === 0) {
    return (
      <div className="page narrow">
        <h1>These seats are no longer held</h1>
        <p><Link to={`/movies/${booking.movieId}/showtimes/${booking.showtimeId}`}>Choose seats again</Link></p>
      </div>
    )
  }

  return (
    <div className="booking">
      <title>Checkout | CinemaKo</title>
      <Breadcrumbs trail={[['Home', '/'], ['My bookings', '/bookings']]} page="Payment" />
      <Stepper current={2} links={[`/movies/${booking.movieId}`, `/movies/${booking.movieId}/showtimes/${booking.showtimeId}`]} />
      <div className="booking-main pay">
        <h1>Check and pay</h1>
        <Countdown seconds={secondsLeft} />
        <p>Look over your seats, then pay by card. Your ticket and invoice arrive by email as soon as the payment is confirmed.</p>
        <p className="quiet">You’ll pay on Stripe’s secure page. This demo runs in test mode, so that page shows euros and no money is taken.</p>
        {(pay.error || release.error) && <p className="notice error" role="alert">{pay.error ?? release.error}</p>}
        <div className="actions">
          <Button className="primary" disabled={pay.busy || release.busy} onClick={pay.run}>
            {pay.busy ? 'Opening Stripe…' : 'Pay by card'}
          </Button>
          <Button disabled={pay.busy || release.busy} onClick={release.run}>Give up these seats</Button>
        </div>
      </div>
      <aside className="panel" aria-label="Your booking"><BookingSummary booking={booking} /></aside>
    </div>
  )
}
