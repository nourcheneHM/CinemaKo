import { memo } from 'react'

const MARKS = { HELD: 'M14 17h12', BOOKED: 'm14 11 12 12m0-12L14 23', selected: 'm13 17 5 5 9-10', mine: 'm13 17 5 5 9-10' }

/** A seat from above, facing up towards the screen. side is the half of a couple seat: it has one armrest. */
export default memo(function SeatIcon({ type, state, side, label }) {
  const left = side === 'right' ? -1 : 8
  const right = side === 'left' ? 41 : 32
  return (
    <svg className={`seat-icon ${type} is-${state}`} viewBox="0 0 40 40" aria-hidden="true">
      {type === 'WHEELCHAIR' ? <rect className="seat-space" x="4" y="3" width="32" height="34" rx="6" /> : (
        <>
          {side !== 'right' && <rect className="seat-arm" x="2" y="11" width="7" height="20" rx="3" />}
          {side !== 'left' && <rect className="seat-arm" x="31" y="11" width="7" height="20" rx="3" />}
          <rect className="seat-back" x={left - 2} y="26" width={right - left + 4} height="12" rx={side ? 3 : 6} />
          <rect className="seat-cushion" x={left} y="4" width={right - left} height="25" rx={side ? 3 : 6} />
          {type === 'VIP' && <path className="seat-trim" d="M13 34h14" />}
        </>
      )}
      {MARKS[state] ? <path className="seat-mark" d={MARKS[state]} />
        : type === 'WHEELCHAIR' ? <path className="seat-mark" d="M18 9v10h7l3 8M18 13h6M15.500 16a7 7 0 1 0 8.500 9" />
          : label && <text className="seat-number" x="20" y="21">{label}</text>}
    </svg>
  )
})
