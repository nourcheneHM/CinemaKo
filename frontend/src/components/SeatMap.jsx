import { t } from 'i18next'
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { price } from '../format.js'
import { mark } from '../i18n.js'
import { curve, facing, isWeakDevice, SEAT_SPACING, seatLabel, seatState, TYPE_NAMES } from '../seats.js'
import { Backdrop } from './Artwork.jsx'
import { Button } from './Button.jsx'
import Icon from './Icon.jsx'
import SeatIcon from './SeatIcon.jsx'
import SeatPreview from './SeatPreview.jsx'

const ROW_PITCH = 1.28 // in seat widths
const SCREEN_SPACE = 0.23 // height kept for the screen, as a share of the map's width
const MAX_ZOOM = 3
const MIN_SEAT = 32 // pixels, for fingers
const STATE_NAMES = { FREE: mark('free'), selected: mark('selected'), mine: mark('held for you'), HELD: mark('held by someone else'), BOOKED: mark('booked') }

const seatsWide = (n) => `calc(var(--seat) * ${n.toFixed(3)})`

/** The whole map is one tab stop; arrow keys move between seats. Zooming enlarges the seats and the box scrolls. */
export default function SeatMap({ seats, selectedIds, mineLabels, locked, onToggle, movie }) {
  const map = useRef(null)
  const [focusedId, setFocusedId] = useState(() => (seats.find((seat) => seat.status === 'FREE') ?? seats[0])?.id)

  const minX = Math.min(...seats.map((seat) => seat.x))
  const maxX = Math.max(...seats.map((seat) => seat.x))
  const columns = (maxX - minX) / SEAT_SPACING + 1
  const bend = curve(maxX)
  const rows = [...Map.groupBy(seats, (seat) => seat.rowLabel)]
  const down = columns * SCREEN_SPACE + rows.length * ROW_PITCH + bend / SEAT_SPACING + 0.5
  const { box, zoom, zoomBy, drag } = useZoom(columns + 3)
  const stage = useRef(null)
  const preview = usePreview(stage, seats)

  function onKeyDown(event) {
    const next = neighbour(rows, seats.find((seat) => seat.id === focusedId), event.key)
    if (!next) return
    event.preventDefault()
    setFocusedId(next.id)
    map.current.querySelector(`[data-seat="${next.id}"]`).focus()
  }

  return (
    <div className="seat-stage" ref={stage} {...preview.events}>
      <div className="seat-scroller" ref={box} style={{ '--across': columns + 3, '--down': down }} {...drag}>
        <div className="seat-map" ref={map} onKeyDown={onKeyDown}
          style={{ '--zoom': zoom, height: seatsWide(down) }}
          role="group" aria-label={t('Seat map. Use the arrow keys to move between seats.')}>
          <div className="map-screen"><Backdrop movie={movie} /></div>
          <div className="seat-rows" style={{ top: seatsWide(columns * SCREEN_SPACE) }}>
            {rows.map(([rowLabel, rowSeats], row) => (
              <div role="group" aria-label={t('Row {{row}}', { row: rowLabel })} key={rowLabel}>
                {labelPlaces(rowSeats).map((x) => (
                  <span key={x} className="row-label" aria-hidden="true"
                    style={{ left: seatsWide((x - minX) / SEAT_SPACING), top: seatsWide(row * ROW_PITCH + (bend - curve(x)) / SEAT_SPACING) }}>{rowLabel}</span>
                ))}
                {rowSeats.map((seat) => {
                  const state = seatState(seat, selectedIds, mineLabels)
                  const taken = state === 'HELD' || state === 'BOOKED'
                  return (
                    <button
                      key={seat.id}
                      type="button"
                      data-seat={seat.id}
                      className={`seat is-${state}`}
                      style={{
                        left: seatsWide((seat.x - minX) / SEAT_SPACING),
                        top: seatsWide(row * ROW_PITCH + (bend - curve(seat.x)) / SEAT_SPACING),
                        rotate: `${-facing(seat.x).toFixed(3)}rad`,
                      }}
                      tabIndex={seat.id === focusedId ? 0 : -1}
                      aria-pressed={state === 'selected' || state === 'mine'}
                      aria-disabled={taken || locked}
                      aria-label={[seatLabel(seat), t(TYPE_NAMES[seat.type]), seat.pairId && t('sold as a pair'), price(seat.price), t(STATE_NAMES[state])].filter(Boolean).join(', ')}
                      onFocus={() => setFocusedId(seat.id)}
                      onClick={() => !taken && !locked && onToggle(seat)}
                    >
                      <SeatIcon type={seat.type} state={state} label={seat.number}
                        side={seat.pairId ? (seat.number % 2 ? 'left' : 'right') : undefined} />
                    </button>
                  )
                })}
              </div>
            ))}
          </div>
        </div>
      </div>
      {preview.place && <SeatPreview place={preview.place} shown={preview.shown} seats={seats} selectedIds={selectedIds} mineLabels={mineLabels} movie={movie} />}
      <div className="zoom-buttons" role="group" aria-label={t('Zoom')}>
        <Button className="round" aria-label={t('Zoom in')} disabled={zoom >= MAX_ZOOM} onClick={() => zoomBy(1.35)}><Icon name="plus" /></Button>
        <Button className="round" aria-label={t('Zoom out')} disabled={zoom <= 1} onClick={() => zoomBy(1 / 1.35)}><Icon name="minus" /></Button>
      </div>
    </div>
  )
}

const PREVIEW_WIDTH = 256
const PREVIEW_HEIGHT = 190

/**
 * Which seat to show the view from: the one under the mouse, the one the keyboard is on, or the one just tapped. Not on
 * weak devices, nor for people who save data: the 3D scene is the largest download of the website.
 */
function usePreview(stage, seats) {
  const [place, setPlace] = useState(null)
  const [shown, setShown] = useState(false)
  const [allowed] = useState(() => !navigator.connection?.saveData && !isWeakDevice())
  const timer = useRef(null)
  useEffect(() => () => clearTimeout(timer.current), [])

  function show(event, delay, seconds) {
    const button = event.target.closest?.('[data-seat]')
    if (!allowed || !button) return
    clearTimeout(timer.current)
    timer.current = setTimeout(() => {
      const around = stage.current.getBoundingClientRect()
      const at = button.getBoundingClientRect()
      const isBelow = at.top - PREVIEW_HEIGHT < Math.max(0, around.top - 24)
      setPlace({
        seat: seats.find((seat) => seat.id === Number(button.dataset.seat)), isBelow,
        x: Math.min(Math.max(at.left + at.width / 2 - around.left, PREVIEW_WIDTH / 2), around.width - PREVIEW_WIDTH / 2),
        y: (isBelow ? at.bottom + 8 : at.top - 8) - around.top,
      })
      setShown(true)
      if (seconds) timer.current = setTimeout(setShown, seconds * 1000, false)
    }, delay)
  }
  function hide() {
    clearTimeout(timer.current)
    setShown(false)
  }

  const events = {
    onPointerOver: (event) => event.pointerType === 'mouse' && (event.buttons ? hide() : event.target.closest('[data-seat]') ? show(event, shown ? 0 : 150) : hide()),
    onPointerLeave: hide,
    onFocus: (event) => event.target.matches(':focus-visible') && show(event, 150), // after the map has scrolled to it
    onBlur: hide,
    onClick: (event) => event.nativeEvent.pointerType === 'touch' && show(event, 0, 4),
    onKeyDown: (event) => event.key === 'Escape' && hide(),
    onScrollCapture: () => setShown(false),
  }
  return { place, shown, events }
}

/**
 * Zoom 1 fits the map in its box. Panning is the box's own scrolling, so touch and the keyboard work by themselves;
 * this adds dragging with the mouse, pinching, and ctrl + wheel (also what a trackpad pinch sends).
 */
function useZoom(seatsAcross) {
  const box = useRef(null)
  const [zoom, setZoom] = useState(1)
  const latest = useRef(1)
  const dragging = useRef(null)

  function zoomBy(factor, clientX, clientY) {
    const element = box.current
    const before = latest.current
    const next = Math.min(MAX_ZOOM, Math.max(1, before * factor))
    if (next === before) return
    const rect = element.getBoundingClientRect()
    const x = (clientX ?? rect.left + rect.width / 2) - rect.left
    const y = (clientY ?? rect.top + rect.height / 2) - rect.top
    const left = ((element.scrollLeft + x) / before) * next - x
    const top = ((element.scrollTop + y) / before) * next - y
    latest.current = next
    setZoom(next)
    // After the new size is drawn, so the point under the fingers stays there
    requestAnimationFrame(() => element.scrollTo(left, top))
  }

  // Layout: the new zoom has to be drawn before the box can scroll to its middle
  useLayoutEffect(() => {
    const element = box.current
    // On a phone the seats would be too small to tap, so start closer, in the middle
    const start = Math.max(1, MIN_SEAT / (element.clientWidth / seatsAcross))
    if (start > 1) {
      latest.current = start
      // oxlint-disable-next-line react/set-state-in-effect -- the box has to be measured first
      setZoom(start)
      requestAnimationFrame(() => element.scrollTo((element.scrollWidth - element.clientWidth) / 2, 0))
    }

    let distance = 0
    function onWheel(event) {
      if (!event.ctrlKey) return
      event.preventDefault()
      zoomBy(Math.exp(-event.deltaY / 200), event.clientX, event.clientY)
    }
    function onTouch(event) {
      if (event.touches.length !== 2) return
      event.preventDefault()
      const [a, b] = event.touches
      const now = Math.hypot(a.clientX - b.clientX, a.clientY - b.clientY)
      if (event.type === 'touchmove') zoomBy(now / distance, (a.clientX + b.clientX) / 2, (a.clientY + b.clientY) / 2)
      distance = now
    }
    // React's own listeners are passive and can't stop the page from zooming
    const options = { passive: false }
    element.addEventListener('wheel', onWheel, options)
    element.addEventListener('touchstart', onTouch, options)
    element.addEventListener('touchmove', onTouch, options)
    return () => {
      element.removeEventListener('wheel', onWheel)
      element.removeEventListener('touchstart', onTouch)
      element.removeEventListener('touchmove', onTouch)
    }
  }, [seatsAcross])

  const drag = {
    onPointerDown: (event) => {
      dragging.current = event.pointerType === 'mouse' && event.button === 0 ? { x: event.clientX, y: event.clientY, moved: false } : null
    },
    onPointerMove: (event) => {
      if (!dragging.current || !event.buttons) return
      const { x, y, moved } = dragging.current
      if (!moved && Math.hypot(event.clientX - x, event.clientY - y) < 5) return
      box.current.scrollBy(x - event.clientX, y - event.clientY)
      dragging.current = { x: event.clientX, y: event.clientY, moved: true }
    },
    // The end of a drag must not choose the seat under the pointer
    onClickCapture: (event) => {
      if (dragging.current?.moved) event.stopPropagation()
      dragging.current = null
    },
  }
  return { box, zoom, zoomBy, drag }
}

/** The row's letter goes at both ends and in every aisle: on a bent row, one at the edge points at the wrong seats. */
function labelPlaces(rowSeats) {
  const xs = rowSeats.map((seat) => seat.x)
  const aisles = xs.slice(1).flatMap((x, i) => (x - xs[i] > SEAT_SPACING * 1.5 ? [(x + xs[i]) / 2] : []))
  return [xs[0] - SEAT_SPACING, ...aisles, xs.at(-1) + SEAT_SPACING]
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
