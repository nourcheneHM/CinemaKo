import { t } from 'i18next'
import { lazy, Suspense, useRef, useState } from 'react'
import { Trans } from 'react-i18next'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import { api } from '../api.js'
import { Backdrop } from '../components/Artwork.jsx'
import { Showing } from '../components/BookingSummary.jsx'
import { Button, ButtonLink } from '../components/Button.jsx'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import Countdown from '../components/Countdown.jsx'
import SeatIcon from '../components/SeatIcon.jsx'
import SeatMap from '../components/SeatMap.jsx'
import Icon from '../components/Icon.jsx'
import Status, { Empty, Skeleton } from '../components/Status.jsx'
import Stepper from '../components/Stepper.jsx'
import { price } from '../format.js'
import { useAction, useFetch, useLiveSeats, useSecondsLeft, useUser } from '../hooks.js'
import { mark } from '../i18n.js'
import { toast } from '../toast.js'
import { NotFound } from './Errors.jsx'
import { bestAvailable, isWeakDevice, MAX_SEATS, seatLabel, toggleSeat, TYPE_NAMES } from '../seats.js'

// three.js is large, so it only loads when someone opens the 3D view
const Hall3D = lazy(() => import('../components/Hall3D.jsx'))

export default function Seats() {
  const { movieId, showtimeId } = useParams()
  const user = useUser()
  const navigate = useNavigate()
  const { pathname, state } = useLocation()

  const movie = useFetch(`/movies/${movieId}`)
  const showtimes = useFetch(`/movies/${movieId}/showtimes`)
  const seatMap = useLiveSeats(showtimeId)
  const bookings = useFetch(user ? '/me/bookings' : null)

  const waitlist = useFetch(user ? '/me/waitlist' : null, 30_000)

  const [selectedIds, setSelectedIds] = useState(state?.seatIds ?? []) // kept through the login page
  const [in3D, setIn3D] = useState(false)
  const [viewSeatId, setViewSeatId] = useState(null)
  const [tooSlow, setTooSlow] = useState(false)
  const [force3D, setForce3D] = useState(false)
  const [limitReached, setLimitReached] = useState(false)
  const [bestNote, setBestNote] = useState(null)
  const stage = useRef(null)

  const lastHold = bookings.data?.find((b) => b.status === 'HELD' && b.showtimeId === Number(showtimeId))
  const secondsLeft = useSecondsLeft(lastHold?.holdExpiresAt)
  const hold = secondsLeft > 0 ? lastHold : null

  const holdSeats = useAction(async (seatIds) => {
    if (!user) return navigate('/login', { state: { from: pathname, seatIds } })
    try {
      await api(`/showtimes/${showtimeId}/holds`, { method: 'POST', body: { seatIds } })
      setSelectedIds([])
      toast(t('Your seats are held for 10 minutes.'))
      bookings.reload()
    } finally {
      seatMap.reload()
    }
  })
  const release = useAction(async (seatIds) => {
    await api(`/showtimes/${showtimeId}/holds/${hold.id}`, { method: 'DELETE' })
    setSelectedIds(seatIds)
    toast(t('Your hold is released. Change your seats and hold them again.'))
    bookings.reload()
    seatMap.reload()
  })

  const wait = useAction(async (method) => {
    if (!user) return navigate('/login', { state: { from: pathname } })
    await api(`/showtimes/${showtimeId}/waitlist`, { method })
    toast(method === 'POST' ? t('You’re on the waitlist.') : t('You left the waitlist.'))
    waitlist.reload()
  })

  const showtime = showtimes.data?.find((s) => s.id === Number(showtimeId))
  if ([movie, seatMap].some(({ error }) => [400, 404].includes(error?.status))) return <NotFound title={t('We can’t find this showing')} />
  if (!movie.data) return <div className="page"><Status of={movie} /></div>
  if (!seatMap.data) return <div className="page"><Status of={seatMap} loading={t('Loading the hall…')}><Skeleton className="skeleton-hall" /></Status></div>
  if (showtimes.data && !showtime) {
    return (
      <div className="page">
        <h1>{t('This showing has already started')}</h1>
        <p><Link to={`/movies/${movieId}`}>{movie.data.eventId ? t('See the other events') : t('See other times for {{title}}', { title: movie.data.title })}</Link></p>
      </div>
    )
  }

  if (!seatMap.data.length) {
    return (
      <div className="page">
        <Empty icon="hall" title={t('This hall has no seats yet')} action={<ButtonLink className="primary" to={`/movies/${movieId}`}>{t('See other times for {{title}}', { title: movie.data.title })}</ButtonLink>} />
      </div>
    )
  }

  const seats = seatMap.data
  const mineLabels = hold?.seats.map((seat) => seat.label) ?? []
  const heldSeats = seats.filter((seat) => mineLabels.includes(seatLabel(seat)))
  const chosen = seats.filter((seat) => selectedIds.includes(seat.id) && seat.status === 'FREE')
  const lost = holdSeats.busy || release.busy ? []
    : seats.filter((seat) => selectedIds.includes(seat.id) && seat.status !== 'FREE' && !mineLabels.includes(seatLabel(seat)))
  const full = !hold && seats.every((seat) => seat.status !== 'FREE')
  const place = waitlist.data?.find((p) => p.showtimeId === Number(showtimeId))
  const viewSeat = seats.find((seat) => seat.id === viewSeatId)

  function toggle(seat) {
    const next = toggleSeat(chosen.map((s) => s.id), seat)
    setBestNote(null)
    setLimitReached(next.length > MAX_SEATS)
    if (next.length <= MAX_SEATS) setSelectedIds(next)
  }

  function chooseBest(count) {
    const best = bestAvailable(seats, count)
    setLimitReached(false)
    if (best) {
      setSelectedIds(best.map((seat) => seat.id))
      // On a phone only part of the map is visible
      stage.current.querySelector(`[data-seat="${best[Math.floor(count / 2)].id}"]`)?.scrollIntoView({ block: 'nearest', inline: 'center' })
    }
    setBestNote(best ? t('We chose {{seats}}.', { seats: best.map(seatLabel).join(', ') })
      : count === 1 ? t('No single seat is left. You can still pick a couple seat or a wheelchair space.')
        : t('There aren’t {{count}} free seats next to each other. Try fewer, or pick them yourself.', { count }))
  }

  function open3D(seatId) {
    setViewSeatId(seatId)
    if (force3D || !isWeakDevice()) setIn3D(true)
    else setTooSlow(true)
  }

  function leave3D() {
    setIn3D(false)
    setTooSlow(true)
  }

  function viewFrom(seat) {
    open3D(seat.id)
    stage.current.scrollIntoView({ block: 'nearest' }) // on a phone the list is below the hall
  }

  const mapProps = {
    seats, mineLabels, onToggle: toggle, movie: movie.data,
    selectedIds: chosen.map((seat) => seat.id), locked: Boolean(hold) || holdSeats.busy,
  }

  // Shown in the panel and, on phones, in a bar that stays at the bottom
  const action = hold
    ? <ButtonLink className="primary" to={`/checkout/${hold.id}/snacks`}>{t('Continue')}</ButtonLink>
    : full ? !place?.position && (
      <Button className="primary" disabled={wait.busy} onClick={() => wait.run('POST')}>{user ? t('Join the waitlist') : t('Log in to join the waitlist')}</Button>
    ) : (
      <Button className="primary" disabled={!chosen.length || holdSeats.busy} onClick={() => holdSeats.run(chosen.map((seat) => seat.id))}>
        {user ? t('Hold seats for 10 minutes') : t('Log in to hold seats')}
      </Button>
    )

  return (
    <div className="booking">
      <title>{`${t('Choose seats for {{title}}', { title: movie.data.title })} | CinemaKo`}</title>
      <Backdrop movie={movie.data} className="is-blurred booking-backdrop" />
      <Breadcrumbs trail={movie.data.eventId ? [[mark('Events'), '/events']] : [[mark('Movies'), '/movies'], [movie.data.title, `/movies/${movieId}`]]} page={t('Choose seats')} />
      <Stepper current={1} links={[`/movies/${movieId}`]} />
      <header className="booking-head">
        <div>
          <h1>{t('Choose your seats')}</h1>
          {seatMap.viewers > 0 && <p className="viewers"><Icon name="eye" /> {t('{{count}} people viewing this showing', { count: seatMap.viewers })}</p>}
        </div>
        <div className="switch" role="group" aria-label={t('Seat view')}>
          <Button aria-pressed={!in3D} onClick={() => setIn3D(false)}>{t('2D map')}</Button>
          <Button aria-pressed={in3D} onClick={() => open3D(null)}>{t('3D hall')}</Button>
        </div>
      </header>

      <div className="booking-main" ref={stage}>
        {!hold && !full && (
          <form className="best" onSubmit={(event) => { event.preventDefault(); chooseBest(Number(event.target.count.value)) }}>
            <label>{t('Seats together')}
              <select name="count" defaultValue="2">{Array.from({ length: MAX_SEATS }, (_, i) => <option key={i}>{i + 1}</option>)}</select>
            </label>
            <Button type="submit" disabled={holdSeats.busy}>{t('Best available')}</Button>
            <p role="status">{bestNote}</p>
          </form>
        )}
        {in3D ? (
          <div className="hall-area">
            <Suspense fallback={<div className="hall-3d skeleton" role="status">{t('Building the hall…')}</div>}>
              <Hall3D {...mapProps} viewSeat={viewSeat} onTooSlow={force3D ? undefined : leave3D} />
            </Suspense>
            {viewSeat && (
              <Button className="leave-seat" onClick={() => setViewSeatId(null)}>{t('Back to the whole hall')}</Button>
            )}
          </div>
        ) : (
          <>
            {tooSlow && (
              <div className="notice" role="status">
                <p>{t('The 3D hall runs slowly on this device, so here is the 2D map.')}</p>
                <Button onClick={() => { setForce3D(true); setTooSlow(false); setIn3D(true) }}>{t('Open 3D anyway')}</Button>
              </div>
            )}
            <SeatMap {...mapProps} />
          </>
        )}
        <Legend />
      </div>

      <aside className="panel" aria-label={t('Your seats')}>
        <Showing movie={movie.data} title={movie.data.title} startsAt={showtime?.startsAt} hallName={showtime?.hallName} />
        {seatMap.error && <p className="notice error" role="alert">{t('The seat map may be out of date.')} {seatMap.error.message}</p>}
        {hold ? (
          <>
            <h2>{t('Your seats are held')}</h2>
            <Countdown seconds={secondsLeft} />
            <SeatList seats={heldSeats} onView={viewFrom} />
            <p className="total"><span>{t('Total')}</span> <strong>{price(hold.total)}</strong></p>
            {action}
            <Button disabled={release.busy} onClick={() => release.run(heldSeats.map((seat) => seat.id))}>{t('Change seats')}</Button>
            {release.error && <p className="notice error" role="alert">{release.error}</p>}
          </>
        ) : full ? (
          <>
            <h2>{t('This showing is full')}</h2>
            <div role="status">
              {place?.position
                ? <p><Trans i18nKey="You’re <b>number {{place}}</b> on the waitlist. We’ll email you when a seat comes free. Be quick then: we can’t keep it for you." values={{ place: place.position }} components={{ b: <strong /> }} /></p>
                : place ? <p>{t('We emailed you about a free seat, but it’s taken again. You can join the waitlist once more.')}</p>
                  : <p>{t('Join the waitlist and we’ll email you when a seat comes free, first come, first served.')}</p>}
            </div>
            {action}
            {place?.position && <Button disabled={wait.busy} onClick={() => wait.run('DELETE')}>{t('Leave the waitlist')}</Button>}
            {wait.error && <p className="notice error" role="alert">{wait.error}</p>}
          </>
        ) : (
          <>
            <h2>{chosen.length ? t('{{count}} seats chosen', { count: chosen.length }) : t('Choose your seats')}</h2>
            {lastHold && <p className="notice" role="status">{t('Your hold ended, so those seats are open to everyone again.')}</p>}
            {chosen.length === 0 && <p className="quiet">{t('Pick up to {{max}}. Couple seats come in pairs.', { max: MAX_SEATS })}</p>}
            <SeatList seats={chosen} onView={viewFrom} />
            <div role="status">
              {lost.length > 0 && <p className="notice">{t('Just taken by someone else: {{seats}}.', { seats: lost.map(seatLabel).join(', ') })}</p>}
              {limitReached && <p className="notice">{t('You can choose up to {{count}} seats.', { count: MAX_SEATS })}</p>}
            </div>
            {action}
            {chosen.length > 0 && <p className="quiet">{t('You’ll see the total before you pay.')}</p>}
            {holdSeats.error && <p className="notice error" role="alert">{holdSeats.error}</p>}
          </>
        )}
      </aside>
      <div className="phone-bar">
        <p><strong>{(hold ? mineLabels : chosen.map(seatLabel)).join(', ') || (full ? place?.position ? t('Number {{place}} on the waitlist', { place: place.position }) : t('This showing is full') : t('No seats yet'))}</strong></p>
        {action}
      </div>
    </div>
  )
}

function SeatList({ seats, onView }) {
  return (
    <ul className="seat-list">
      {seats.map((seat) => (
        <li key={seat.id}>
          <strong>{seatLabel(seat)}</strong>
          <span>{t(TYPE_NAMES[seat.type])}</span>
          <span>{price(seat.price)}</span>
          <Button className="link" onClick={() => onView(seat)}>{t('View from your seat')}<span className="sr-only"> {seatLabel(seat)}</span></Button>
        </li>
      ))}
    </ul>
  )
}

function Legend() {
  return (
    <ul className="legend" aria-label={t('What the seats mean')}>
      {Object.entries(TYPE_NAMES).map(([type, name]) => <li key={type}><SeatIcon type={type} state="FREE" />{t(name)}</li>)}
      <li><SeatIcon type="STANDARD" state="selected" />{t('Yours')}</li>
      <li><SeatIcon type="STANDARD" state="HELD" />{t('Held')}</li>
      <li><SeatIcon type="STANDARD" state="BOOKED" />{t('Booked')}</li>
    </ul>
  )
}
