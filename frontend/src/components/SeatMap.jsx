import { useEffect, useRef, useState } from 'react'
import Still from './Still.jsx'
import { price } from '../format.js'
import { seatLabel, seatState, TYPE_NAMES } from '../seats.js'

const SEAT_SPACING = 0.6 // metres between neighbouring seats in the database
const STATE_NAMES = { FREE: 'free', selected: 'selected', mine: 'held for you', HELD: 'held by someone else', BOOKED: 'booked' }
const STATE_MARKS = { HELD: '–', BOOKED: '×' }

/** The whole map is one tab stop; arrow keys move between seats. */
export default function SeatMap({ seats, selectedIds, mineLabels, locked, onToggle, movie }) {
  const map = useRef(null)
  const scroller = useRef(null)
  const [focusedId, setFocusedId] = useState(() => (seats.find((seat) => seat.status === 'FREE') ?? seats[0])?.id)

  const minX = Math.min(...seats.map((seat) => seat.x))
  const maxX = Math.max(...seats.map((seat) => seat.x))
  const columns = (maxX - minX) / SEAT_SPACING + 1
  const rows = [...Map.groupBy(seats, (seat) => seat.rowLabel)]

  // On a phone the map is wider than the screen, so start in the middle
  useEffect(() => {
    const box = scroller.current
    box.scrollLeft = (box.scrollWidth - box.clientWidth) / 2
  }, [])

  function onKeyDown(event) {
    const next = neighbour(rows, seats.find((seat) => seat.id === focusedId), event.key)
    if (!next) return
    event.preventDefault()
    setFocusedId(next.id)
    map.current.querySelector(`[data-seat="${next.id}"]`).focus()
  }

  return (
    <div className="seat-scroller" ref={scroller}>
      <div className="seat-map" ref={map} style={{ '--columns': columns }} onKeyDown={onKeyDown}
        role="group" aria-label="Seat map. Use the arrow keys to move between seats.">
        <Still movie={movie} className="map-screen" />
        {rows.map(([rowLabel, rowSeats]) => (
          <div className="seat-row" role="group" aria-label={`Row ${rowLabel}`} key={rowLabel}>
            <span className="row-label" aria-hidden="true">{rowLabel}</span>
            {rowSeats.map((seat) => {
              const state = seatState(seat, selectedIds, mineLabels)
              const taken = state === 'HELD' || state === 'BOOKED'
              return (
                <button
                  key={seat.id}
                  type="button"
                  data-seat={seat.id}
                  className={`seat ${seat.type} is-${state} ${seat.pairId ? (seat.number % 2 ? 'pair-left' : 'pair-right') : ''}`}
                  style={{ '--column': (seat.x - minX) / SEAT_SPACING }}
                  tabIndex={seat.id === focusedId ? 0 : -1}
                  aria-pressed={state === 'selected' || state === 'mine'}
                  aria-disabled={taken || locked}
                  aria-label={`${seatLabel(seat)}, ${TYPE_NAMES[seat.type]}${seat.pairId ? ', sold as a pair' : ''}, ${price(seat.price)}, ${STATE_NAMES[state]}`}
                  onFocus={() => setFocusedId(seat.id)}
                  onClick={() => !taken && !locked && onToggle(seat)}
                >
                  <span aria-hidden="true">{STATE_MARKS[state] ?? seat.number}</span>
                </button>
              )
            })}
          </div>
        ))}
      </div>
    </div>
  )
}

function neighbour(rows, seat, key) {
  const rowIndex = rows.findIndex(([label]) => label === seat.rowLabel)
  const row = rows[rowIndex][1]
  const index = row.indexOf(seat)
  if (key === 'ArrowLeft') return row[index - 1]
  if (key === 'ArrowRight') return row[index + 1]
  if (key === 'Home') return row[0]
  if (key === 'End') return row.at(-1)
  const target = key === 'ArrowUp' ? rows[rowIndex - 1] : key === 'ArrowDown' ? rows[rowIndex + 1] : null
  return target?.[1].reduce((best, other) => (Math.abs(other.x - seat.x) < Math.abs(best.x - seat.x) ? other : best))
}
