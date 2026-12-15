import { formatCountdown } from '../format.js'

/** The ticking number is hidden from screen readers; they hear one message per minute instead. */
export default function Countdown({ seconds }) {
  const minutes = Math.ceil(seconds / 60)
  return (
    <p className={`countdown ${seconds < 120 ? 'urgent' : ''}`}>
      <span aria-hidden="true">Held for you for <strong>{formatCountdown(seconds)}</strong></span>
      <span className="sr-only" role="status">
        {seconds > 0 ? `Seats held for ${minutes} more ${minutes === 1 ? 'minute' : 'minutes'}` : 'The hold has ended'}
      </span>
    </p>
  )
}
