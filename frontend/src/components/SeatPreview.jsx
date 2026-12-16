import { t } from 'i18next'
import { Component, lazy, Suspense } from 'react'
import { seatLabel } from '../seats.js'
import { Backdrop } from './Artwork.jsx'

const SeatView = lazy(() => import('./Hall3D.jsx').then((hall) => ({ default: hall.SeatView })))

/**
 * A small look at the screen from one seat. place is {seat, x, y, isBelow}. When it isn't shown the 3D scene stays, so
 * the next seat appears at once. Decorative: "View from your seat" gives the same, larger and with words.
 */
export default function SeatPreview({ place, shown, ...view }) {
  return (
    <div className={`seat-preview ${shown ? 'is-shown' : ''} ${place.isBelow ? 'is-below' : ''}`} style={{ left: place.x, top: place.y }} aria-hidden="true">
      <div className="seat-preview-picture">
        <Quiet>
          <Suspense fallback={<Backdrop movie={view.movie} />}><SeatView {...view} seat={place.seat} /></Suspense>
        </Quiet>
      </div>
      <p>{t('View from {{seat}}', { seat: seatLabel(place.seat) })}</p>
    </div>
  )
}

/** An extra that can't load (no network, no graphics) must not take the seat picker down with it. */
class Quiet extends Component {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  render() {
    return this.state.failed ? null : this.props.children
  }
}
