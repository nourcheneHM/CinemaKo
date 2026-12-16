import { Link } from 'react-router'

const STEPS = ['Showtime', 'Seats', 'Snacks', 'Payment', 'Ticket']

/** Where you are in the booking. current is 0 to 4; links[i] is where a finished step can be changed. */
export default function Stepper({ current, links = [] }) {
  return (
    <nav aria-label="Booking steps" className="stepper">
      <ol>
        {STEPS.map((name, i) => (
          <li key={name} className={i < current ? 'is-done' : ''} aria-current={i === current ? 'step' : undefined}>
            <span className="step-dot" aria-hidden="true">{i < current ? '✓' : i + 1}</span>
            {i < current && links[i] ? <Link to={links[i]}>{name}</Link> : <span>{name}</span>}
            {i < current && <span className="sr-only"> (done)</span>}
          </li>
        ))}
      </ol>
    </nav>
  )
}
