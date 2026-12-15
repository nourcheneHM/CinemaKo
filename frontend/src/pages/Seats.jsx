import { lazy, Suspense, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import { api } from '../api.js'
import Countdown from '../components/Countdown.jsx'
import SeatMap from '../components/SeatMap.jsx'
import Status from '../components/Status.jsx'
import { formatDay, formatTime, price } from '../format.js'
import { useAction, useFetch, useSecondsLeft, useUser } from '../hooks.js'
import { MAX_SEATS, seatLabel, toggleSeat, TYPE_NAMES } from '../seats.js'

// three.js is large, so it only loads when someone opens the 3D view
const Hall3D = lazy(() => import('../components/Hall3D.jsx'))

export default function Seats() {
  const { movieId, showtimeId } = useParams()
  const user = useUser()
  const navigate = useNavigate()
  const { pathname, state } = useLocation()

  const movie = useFetch(`/movies/${movieId}`)
  const showtimes = useFetch(`/movies/${movieId}/showtimes`)
  const seatMap = useFetch(`/showtimes/${showtimeId}/seats`, 5000)
  const bookings = useFetch(user ? '/me/bookings' : null)

  const [selectedIds, setSelectedIds] = useState(state?.seatIds ?? []) // kept through the login page
  const [in3D, setIn3D] = useState(false)
  const [viewSeatId, setViewSeatId] = useState(null)
  const [limitReached, setLimitReached] = useState(false)
  const stage = useRef(null)

  const lastHold = bookings.data?.find((b) => b.status === 'HELD' && b.showtimeId === Number(showtimeId))
  const secondsLeft = useSecondsLeft(lastHold?.holdExpiresAt)
  const hold = secondsLeft > 0 ? lastHold : null

  const holdSeats = useAction(async (seatIds) => {
    if (!user) return navigate('/login', { state: { from: pathname, seatIds } })
    try {
      await api(`/showtimes/${showtimeId}/holds`, { method: 'POST', body: { seatIds } })
      setSelectedIds([])
      bookings.reload()
    } finally {
      seatMap.reload()
    }
  })
  const release = useAction(async (seatIds) => {
    await api(`/showtimes/${showtimeId}/holds/${hold.id}`, { method: 'DELETE' })
    setSelectedIds(seatIds)
    bookings.reload()
    seatMap.reload()
  })

  const showtime = showtimes.data?.find((s) => s.id === Number(showtimeId))
  if (!movie.data) return <div className="page"><Status of={movie} /></div>
  if (!seatMap.data) return <div className="page"><Status of={seatMap} loading="Loading the hall…" /></div>
  if (showtimes.data && !showtime) {
    return (
      <div className="page">
        <h1>This showing has already started</h1>
        <p><Link to={`/movies/${movieId}`}>See other times for {movie.data.title}</Link></p>
      </div>
    )
  }

  const seats = seatMap.data
  const mineLabels = hold?.seats.map((seat) => seat.label) ?? []
  const heldSeats = seats.filter((seat) => mineLabels.includes(seatLabel(seat)))
  const chosen = seats.filter((seat) => selectedIds.includes(seat.id) && seat.status === 'FREE')
  const lost = holdSeats.busy || release.busy ? []
    : seats.filter((seat) => selectedIds.includes(seat.id) && seat.status !== 'FREE' && !mineLabels.includes(seatLabel(seat)))
  const viewSeat = seats.find((seat) => seat.id === viewSeatId)

  function toggle(seat) {
    const next = toggleSeat(chosen.map((s) => s.id), seat)
    setLimitReached(next.length > MAX_SEATS)
    if (next.length <= MAX_SEATS) setSelectedIds(next)
  }

  function viewFrom(seat) {
    setViewSeatId(seat.id)
    setIn3D(true)
    stage.current.scrollIntoView({ block: 'nearest' }) // on a phone the list is below the hall
  }

  const mapProps = {
    seats, mineLabels, onToggle: toggle, movie: movie.data,
    selectedIds: chosen.map((seat) => seat.id), locked: Boolean(hold) || holdSeats.busy,
  }

  return (
    <div className="picker">
      <title>{`Choose seats for ${movie.data.title} | CinemaKo`}</title>
      <header className="picker-head">
        <div>
          <h1 className="film-title"><Link to={`/movies/${movieId}`}>{movie.data.title}</Link></h1>
          {showtime && <p>{formatDay(showtime.startsAt)} at {formatTime(showtime.startsAt)}, {showtime.hallName}</p>}
        </div>
        <div className="switch" role="group" aria-label="Seat view">
          <button type="button" aria-pressed={!in3D} onClick={() => setIn3D(false)}>2D map</button>
          <button type="button" aria-pressed={in3D} onClick={() => { setIn3D(true); setViewSeatId(null) }}>3D hall</button>
        </div>
      </header>

      <div className="picker-stage" ref={stage}>
        {in3D ? (
          <>
            <Suspense fallback={<p className="hall-3d quiet" role="status">Building the hall…</p>}>
              <Hall3D {...mapProps} viewSeat={viewSeat} />
            </Suspense>
            {viewSeat && (
              <button type="button" className="leave-seat" onClick={() => setViewSeatId(null)}>Back to the whole hall</button>
            )}
          </>
        ) : <SeatMap {...mapProps} />}
        <Legend />
      </div>

      <aside className="picker-panel" aria-label="Your seats">
        {seatMap.error && <p className="notice error" role="alert">The seat map may be out of date. {seatMap.error.message}</p>}
        {hold ? (
          <>
            <h2>Your seats are held</h2>
            <Countdown seconds={secondsLeft} />
            <SeatList seats={heldSeats} onView={viewFrom} />
            <p className="total"><span>Total</span> <strong>{price(hold.total)}</strong></p>
            <Link className="button primary" to={`/checkout/${hold.id}`}>Continue to payment</Link>
            <button type="button" disabled={release.busy} onClick={() => release.run(heldSeats.map((seat) => seat.id))}>Change seats</button>
            {release.error && <p className="notice error" role="alert">{release.error}</p>}
          </>
        ) : (
          <>
            <h2>{chosen.length ? `${chosen.length} ${chosen.length === 1 ? 'seat' : 'seats'} chosen` : 'Choose your seats'}</h2>
            {lastHold && <p className="notice" role="status">Your hold ended, so those seats are open to everyone again.</p>}
            {chosen.length === 0 && <p className="quiet">Pick up to {MAX_SEATS}. Couple seats come in pairs.</p>}
            <SeatList seats={chosen} onView={viewFrom} />
            <div role="status">
              {lost.length > 0 && <p className="notice">{lost.map(seatLabel).join(', ')} {lost.length === 1 ? 'was' : 'were'} just taken by someone else.</p>}
              {limitReached && <p className="notice">You can choose up to {MAX_SEATS} seats.</p>}
            </div>
            <button type="button" className="primary" disabled={!chosen.length || holdSeats.busy} onClick={() => holdSeats.run(chosen.map((seat) => seat.id))}>
              {user ? 'Hold seats for 10 minutes' : 'Log in to hold seats'}
            </button>
            {chosen.length > 0 && <p className="quiet">You’ll see the total before you pay.</p>}
            {holdSeats.error && <p className="notice error" role="alert">{holdSeats.error}</p>}
          </>
        )}
      </aside>
    </div>
  )
}

function SeatList({ seats, onView }) {
  return (
    <ul className="seat-list">
      {seats.map((seat) => (
        <li key={seat.id}>
          <strong>{seatLabel(seat)}</strong>
          <span>{TYPE_NAMES[seat.type]}</span>
          <span>{price(seat.price)}</span>
          <button type="button" className="link" onClick={() => onView(seat)}>View from your seat<span className="sr-only"> {seatLabel(seat)}</span></button>
        </li>
      ))}
    </ul>
  )
}

function Legend() {
  return (
    <ul className="legend" aria-label="Seat colours">
      {Object.entries(TYPE_NAMES).map(([type, name]) => <li key={type}><span className={`swatch ${type}`} />{name}</li>)}
      <li><span className="swatch is-selected" />Yours</li>
      <li><span className="swatch is-HELD">–</span>Held</li>
      <li><span className="swatch is-BOOKED">×</span>Booked</li>
    </ul>
  )
}
