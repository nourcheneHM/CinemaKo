import { t } from 'i18next'
import { Link } from 'react-router'
import { mark } from '../i18n.js'
import Icon from './Icon.jsx'

const STEPS = [mark('Showtime'), mark('Seats'), mark('Snacks'), mark('Payment'), mark('Ticket')]

/** Where you are in the booking. current is 0 to 4; links[i] is where a finished step can be changed. */
export default function Stepper({ current, links = [] }) {
  return (
    <nav aria-label={t('Booking steps')} className="stepper">
      <ol>
        {STEPS.map((name, i) => (
          <li key={name} className={i < current ? 'is-done' : ''} aria-current={i === current ? 'step' : undefined}>
            <span className="step-dot" aria-hidden="true">{i < current ? <Icon name="check" /> : i + 1}</span>
            {i < current && links[i] ? <Link to={links[i]}>{t(name)}</Link> : <span>{t(name)}</span>}
            {i < current && <span className="sr-only"> {t('(done)')}</span>}
          </li>
        ))}
      </ol>
    </nav>
  )
}
