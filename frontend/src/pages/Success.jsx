import { motion } from 'motion/react'
import { useState } from 'react'
import { Link, useParams } from 'react-router'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import Status from '../components/Status.jsx'
import Stepper from '../components/Stepper.jsx'
import Ticket from '../components/Ticket.jsx'
import { useFetch, useSecondsLeft } from '../hooks.js'
import { NotFound } from './Errors.jsx'

/** Stripe sends people here, but only the webhook marks a booking as paid, so wait for that. */
export default function Success() {
  const { bookingId } = useParams()
  const [waiting, setWaiting] = useState(true)
  const [patienceEnds] = useState(() => new Date(Date.now() + 45_000).toISOString())
  const patience = useSecondsLeft(waiting ? patienceEnds : null)
  const bookings = useFetch('/me/bookings', waiting ? 2000 : undefined)
  const booking = bookings.data?.find((b) => b.id === Number(bookingId))

  const settled = bookings.data && (!booking || booking.status === 'PAID' || booking.status === 'REFUNDED')
  if (settled && waiting) setWaiting(false)

  if (!bookings.data) return <div className="page"><Status of={bookings} loading="Checking your payment…" /></div>
  if (!booking) return <NotFound what="booking" />

  if (booking.status === 'PAID') {
    return (
      <div className="page">
        <title>Your ticket | CinemaKo</title>
        <Breadcrumbs trail={[['Home', '/'], ['Tickets', '/me/tickets']]} page="Your ticket" />
        <Stepper current={4} />
        <h1 role="status">You’re booked</h1>
        <motion.div initial={{ opacity: 0, y: 48 }} animate={{ opacity: 1, y: 0 }} transition={{ type: 'spring', stiffness: 120, damping: 18 }}>
          <Ticket booking={booking} />
        </motion.div>
        <p>You can find this ticket again in <Link to="/me/tickets">your tickets</Link>.</p>
      </div>
    )
  }
  if (booking.status === 'REFUNDED') {
    return (
      <div className="page">
        <h1 role="status">Your payment was refunded</h1>
        <p>It arrived after your hold had ended and the seats were released, so the full amount is on its way back to your card.</p>
        <p><Link to={`/movies/${booking.movieId}`}>Choose another showing</Link></p>
      </div>
    )
  }
  return (
    <div className="page">
      <title>Confirming your payment | CinemaKo</title>
      <Stepper current={3} />
      <h1>Confirming your payment</h1>
      <p role="status">
        {patience > 0
          ? 'This usually takes a few seconds. Your ticket will appear here.'
          : 'This is taking longer than usual. You don’t need to pay again: the ticket will appear here and in my bookings once the payment is confirmed.'}
      </p>
      {bookings.error && <p className="notice error" role="alert">{bookings.error.message}</p>}
      <p><Link to="/me/tickets">Go to your tickets</Link></p>
    </div>
  )
}
