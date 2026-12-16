import { t } from 'i18next'
import { useNavigate, useParams } from 'react-router'
import { api } from '../api.js'
import { Button } from '../components/Button.jsx'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import BookingSummary from '../components/BookingSummary.jsx'
import Countdown from '../components/Countdown.jsx'
import HeldBooking from '../components/HeldBooking.jsx'
import Stepper from '../components/Stepper.jsx'
import { useAction } from '../hooks.js'
import { mark } from '../i18n.js'
import { toast } from '../toast.js'

/** The last step before Stripe, and where Stripe sends people who cancel. */
export default function Checkout() {
  const { bookingId } = useParams()
  return <HeldBooking id={bookingId}>{(booking, secondsLeft) => <Payment booking={booking} secondsLeft={secondsLeft} />}</HeldBooking>
}

function Payment({ booking, secondsLeft }) {
  const navigate = useNavigate()
  const pay = useAction(async () => {
    const { url } = await api(`/bookings/${booking.id}/checkout`, { method: 'POST' })
    window.location.assign(url)
  })
  const release = useAction(async () => {
    await api(`/showtimes/${booking.showtimeId}/holds/${booking.id}`, { method: 'DELETE' })
    toast(t('Your seats are released.'))
    navigate(`/movies/${booking.movieId}/showtimes/${booking.showtimeId}`)
  })

  return (
    <div className="booking">
      <title>{`${t('Checkout')} | CinemaKo`}</title>
      <Breadcrumbs trail={[[mark('Tickets'), '/me/tickets']]} page={t('Payment')} />
      <Stepper current={3} links={[`/movies/${booking.movieId}`, `/movies/${booking.movieId}/showtimes/${booking.showtimeId}`, `/checkout/${booking.id}/snacks`]} />
      <div className="booking-main pay">
        <h1>{t('Check and pay')}</h1>
        <Countdown seconds={secondsLeft} />
        <p>{t('Look over your booking, then pay by card. Your ticket and invoice arrive by email as soon as the payment is confirmed.')}</p>
        <p className="quiet">{t('You’ll pay on Stripe’s secure page. This demo runs in test mode, so that page shows euros and no money is taken.')}</p>
        {(pay.error || release.error) && <p className="notice error" role="alert">{pay.error ?? release.error}</p>}
        <div className="actions">
          <Button className="primary" disabled={pay.busy || release.busy} onClick={pay.run}>
            {pay.busy ? t('Opening Stripe…') : t('Pay by card')}
          </Button>
          <Button disabled={pay.busy || release.busy} onClick={release.run}>{t('Give up these seats')}</Button>
        </div>
      </div>
      <aside className="panel" aria-label={t('Your booking')}><BookingSummary booking={booking} /></aside>
    </div>
  )
}
