import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api.js'
import { startsIn } from '../diary.js'
import { formatDay, formatRange, formatTime } from '../format.js'
import { useAction, useFile, useSecondsLeft } from '../hooks.js'
import { DIRECTIONS_URL } from '../site.js'
import { toast } from '../toast.js'
import { Backdrop, backdropUrl } from './Artwork.jsx'
import { Button } from './Button.jsx'
import Icon from './Icon.jsx'
import Status, { Skeleton } from './Status.jsx'

const NOTES = { EVENT: 'Event', HIRE: 'Your private hire', WAITLIST: 'Waitlist' }
const count = (n, one, many) => `${n} ${n === 1 ? one : many}`

/** A film from the watchlist on the day it comes out: only the outline of a plan. */
export function GhostCard({ plan }) {
  return (
    <Link className="ghost" to={`/movies/${plan.movieId}`}>
      <Backdrop movie={plan} />
      <span className="plan-text">
        <span>On your watchlist</span>
        <strong className="display">{plan.title}</strong>
        <span>Release day</span>
      </span>
    </Link>
  )
}

/** The front is the poster with a ticket stub, the back has the codes and what you can do. onTicket opens the whole ticket. */
export default function PlanCard({ plan, onTicket, onCancelHire, onChange }) {
  const { kind } = plan
  const [turned, setTurned] = useState(null) // null until the first time, when the codes load
  const front = useRef(null)
  const back = useRef(null)
  const left = useSecondsLeft(plan.startsAt)
  const isOver = useSecondsLeft(plan.endsAt) === 0
  const isBooking = kind === 'BOOKING' || kind === 'EVENT'
  const title = plan.title ?? 'Private hire'

  // The side that had the focus can't be used any more
  useEffect(() => {
    if (turned !== null) (turned ? back : front).current.focus({ preventScroll: true })
  }, [turned])

  return (
    <article className={`plan ${kind} ${turned ? 'is-turned' : ''} ${isOver ? 'is-over' : ''}`} aria-label={`${title}, ${formatDay(plan.startsAt)}`}
      onKeyDown={(event) => event.key === 'Escape' && turned && setTurned(false)}>
      <div className="plan-inner">
        <button type="button" ref={front} className="plan-front" inert={!!turned} onClick={() => setTurned(true)}>
          {backdropUrl(plan) ? <Backdrop movie={plan} /> : <span className="plan-curtain" />}
          <span className="plan-text">
            {NOTES[kind] && <span>{NOTES[kind]}</span>}
            <strong className="display">{plan.title ?? plan.hallName}</strong>
            <span className="plan-time">{formatTime(plan.startsAt)}{kind === 'HIRE' && ` to ${formatTime(plan.endsAt)}`}</span>
            {plan.title && <span>{plan.hallName}</span>}
            <span className="plan-facts">
              {isBooking && count(plan.people, 'seat', 'seats')}
              {kind === 'HIRE' && count(plan.people, 'guest', 'guests')}
              {kind === 'WAITLIST' && (plan.position ? `Number ${plan.position} in line` : 'A seat came free')}
              {plan.snacks && <><Icon name="snack" /><span className="sr-only">, with snacks</span></>}
            </span>
          </span>
          <span className="stub-place">
            <span>{isOver ? 'Finished' : 'Showing now'}</span>
            {/* Torn off at the start, if someone is looking */}
            <AnimatePresence initial={false}>
              {left > 0 && (
                <motion.span key="stub" className="stub" exit={{ rotate: -16, x: -24, y: 160, opacity: 0 }} transition={{ duration: 0.9, ease: [0.4, 0, 0.9, 0.6] }}>
                  {startsIn(left)}
                </motion.span>
              )}
            </AnimatePresence>
          </span>
          <span className="sr-only">. Turn the card over</span>
        </button>
        <div className="plan-back" inert={!turned}>
          <Button ref={back} className="round plain plan-turn" aria-label={`Turn ${title} back`} onClick={() => setTurned(false)}><Icon name="back" /></Button>
          {isBooking && <Code plan={plan} wanted={turned !== null} />}
          {kind === 'HIRE' && <p><strong>{plan.hallName}</strong><br />{formatRange(plan.startsAt, plan.endsAt)}</p>}
          {kind === 'WAITLIST' && <p>{plan.position ? 'We’ll email you when a seat comes free.' : 'We emailed you about a free seat. Be quick, we can’t keep it for you.'}</p>}
          <Actions plan={plan} wanted={turned !== null} canCancel={left > 0} onTicket={onTicket} onCancelHire={onCancelHire} onChange={onChange} />
        </div>
      </div>
    </article>
  )
}

function Code({ plan, wanted }) {
  const image = useFile(wanted ? `/bookings/${plan.id}/ticket` : null)
  return (
    <div className="plan-code">
      {wanted && <Status of={image} loading="Loading your code…"><Skeleton className="plan-qr" /></Status>}
      {image.url && <img className="plan-qr" src={image.url} width="240" height="240" alt="Ticket QR code" />}
      {plan.ticketUsedAt && <p>Ticket used</p>}
      {plan.pickupCode && <p>{plan.snacksCollectedAt ? 'Snacks picked up' : <>Snack code <strong>{plan.pickupCode}</strong></>}</p>}
    </div>
  )
}

function Actions({ plan, wanted, canCancel, onTicket, onCancelHire, onChange }) {
  const { kind, id } = plan
  const isHire = kind === 'HIRE'
  const isWaiting = kind === 'WAITLIST'
  const calendar = useFile(wanted && !isWaiting ? `/${isHire ? 'hall-requests' : 'bookings'}/${id}/calendar` : null)
  const leave = useAction(async () => {
    await api(`/showtimes/${plan.showtimeId}/waitlist`, { method: 'DELETE' })
    toast('You left the waitlist.')
    onChange()
  })
  return (
    <ul className="plan-actions">
      {!isHire && !isWaiting && <li><button type="button" onClick={() => onTicket(id)}><Icon name="ticket" /> Open ticket</button></li>}
      {isWaiting && <li><Link to={`/movies/${plan.movieId}/showtimes/${plan.showtimeId}`}><Icon name="ticket" /> See the seats</Link></li>}
      {calendar.url && <li><a href={calendar.url} download={`cinemako-${isHire ? 'hire-' : ''}${id}.ics`}><Icon name="calendar" /> Add to calendar</a></li>}
      {calendar.error && <li role="alert">{calendar.error.message}</li>}
      <li><a href={DIRECTIONS_URL} target="_blank" rel="noreferrer"><Icon name="pin" /> Get directions<span className="sr-only"> (opens a new tab)</span></a></li>
      {isHire && canCancel && <li><button type="button" onClick={() => onCancelHire(plan)}><Icon name="close" /> Cancel hire</button></li>}
      {isWaiting && <li><button type="button" disabled={leave.busy} onClick={leave.run}><Icon name="close" /> Leave waitlist</button></li>}
      {leave.error && <li role="alert">{leave.error}</li>}
    </ul>
  )
}
