import { t } from 'i18next'
import { useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { api } from '../api.js'
import BookingSummary from '../components/BookingSummary.jsx'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import { Button } from '../components/Button.jsx'
import Countdown from '../components/Countdown.jsx'
import Field from '../components/Field.jsx'
import HeldBooking from '../components/HeldBooking.jsx'
import Icon from '../components/Icon.jsx'
import Status, { Empty, Skeleton } from '../components/Status.jsx'
import Stepper from '../components/Stepper.jsx'
import { price } from '../format.js'
import { useAction, useFetch } from '../hooks.js'
import { mark, stored } from '../i18n.js'
import { changeQuantity, MAX_OF_EACH, orderOf } from '../snacks.js'

/** Between the seats and the payment. Skipping it is fine. */
export default function Snacks() {
  const { bookingId } = useParams()
  return <HeldBooking id={bookingId}>{(booking, secondsLeft) => <SnackStep held={booking} secondsLeft={secondsLeft} />}</HeldBooking>
}

function SnackStep({ held, secondsLeft }) {
  const navigate = useNavigate()
  const menu = useFetch('/snacks')
  const loyalty = useFetch('/me/loyalty')
  const [booking, setBooking] = useState(held) // as the server last answered
  const [order, setOrder] = useState(() => orderOf(held)) // as clicked, a moment ahead
  const wanted = useRef(order)

  const save = useAction(async () => {
    let saved = booking
    try {
      // Clicks while a request is under way go together in the next one
      for (let sent; sent !== wanted.current;) {
        sent = wanted.current
        saved = await api(`/bookings/${held.id}/snacks`, { method: 'PUT', body: sent })
        setBooking(saved)
      }
    } catch (error) {
      wanted.current = orderOf(saved)
      setOrder(wanted.current)
      menu.reload() // it may have changed
      throw error
    }
  })
  function change(next) {
    wanted.current = next
    setOrder(next)
    if (!save.busy) save.run()
  }

  // Points this booking already spends can be used again here
  const points = (loyalty.data?.points ?? 0) + held.snacks.reduce((sum, line) => sum + line.points, 0)
  const cost = loyalty.data?.freeSnackPoints
  const freeChoices = menu.data?.filter((snack) => snack.kind === 'SNACK') ?? []
  const next = (
    <Button className="primary" disabled={save.busy} onClick={() => navigate(`/checkout/${held.id}`)}>
      {booking.snacks.length ? t('Continue to payment') : t('Continue without snacks')}
    </Button>
  )

  return (
    <div className="booking">
      <title>{`${t('Snacks')} | CinemaKo`}</title>
      <Breadcrumbs trail={[[mark('Tickets'), '/me/tickets']]} page={t('Snacks')} />
      <Stepper current={2} links={[`/movies/${held.movieId}`, `/movies/${held.movieId}/showtimes/${held.showtimeId}`]} />
      <div className="booking-main">
        <h1>{t('Add something to eat?')}</h1>
        <Countdown seconds={secondsLeft} />
        {booking.checkoutStarted ? (
          <p className="notice">{t('You already opened the payment page, so your snacks are fixed. To change them, give up these seats on the next step and start again.')}</p>
        ) : (
          <>
            <p className="quiet">{t('You pay for everything together. At the counter, show the pickup code on your ticket.')}</p>
            <Status of={menu}><Skeleton className="skeleton-row" lines={3} /></Status>
            {menu.data?.length === 0 && <Empty icon="snack" title={t('The snack counter is closed')}>{t('Continue to pay for your seats.')}</Empty>}
            <ul className="menu">
              {menu.data?.map((snack) => {
                const quantity = order.quantities[snack.id] ?? 0
                const name = stored(snack.name)
                return (
                  <li key={snack.id} className={quantity ? 'is-chosen' : ''}>
                    <div className="menu-picture">{snack.imageUrl && <img src={snack.imageUrl} alt="" loading="lazy" />}</div>
                    <div className="menu-text">
                      <h2>{name}</h2>
                      <p className="quiet">{stored(snack.description)}</p>
                    </div>
                    <strong>{price(snack.price)}</strong>
                    <div className="quantity" role="group" aria-label={name}>
                      <Button className="round" aria-label={t('One less: {{name}}', { name })} disabled={quantity === 0} onClick={() => change(changeQuantity(order, snack.id, -1))}><Icon name="minus" /></Button>
                      <output aria-label={t('How many: {{name}}', { name })}>{quantity}</output>
                      <Button className="round" aria-label={t('One more: {{name}}', { name })} disabled={quantity === MAX_OF_EACH} onClick={() => change(changeQuantity(order, snack.id, 1))}><Icon name="plus" /></Button>
                    </div>
                  </li>
                )
              })}
            </ul>
            {points >= cost && freeChoices.length > 0 && (
              <div className="free-snack">
                <Field label={t('Your free snack')} type="select" value={order.freeSnackId ?? ''} hint={t('You have {{count}} points. A free snack takes {{cost}}.', { count: points, cost })}
                  options={[['', t('Keep my points')], ...freeChoices.map((snack) => [snack.id, stored(snack.name)])]}
                  onChange={(event) => change({ ...order, freeSnackId: event.target.value ? Number(event.target.value) : null })} />
              </div>
            )}
          </>
        )}
      </div>
      <aside className="panel" aria-label={t('Your booking')}>
        <BookingSummary booking={booking} />
        {save.error && <p className="notice error" role="alert">{save.error}</p>}
        {next}
      </aside>
      <div className="phone-bar"><p>{t('Total')} <strong>{price(booking.total)}</strong></p>{next}</div>
    </div>
  )
}
