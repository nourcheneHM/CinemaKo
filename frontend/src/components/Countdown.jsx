import { t } from 'i18next'
import { Trans } from 'react-i18next'
import { formatCountdown } from '../format.js'

/** The ticking number is hidden from screen readers; they hear one message per minute instead. */
export default function Countdown({ seconds }) {
  const minutes = Math.ceil(seconds / 60)
  return (
    <p className={`countdown ${seconds < 120 ? 'urgent' : ''}`}>
      <span aria-hidden="true"><Trans i18nKey="Held for you for <b>{{time}}</b>" values={{ time: formatCountdown(seconds) }} components={{ b: <strong /> }} /></span>
      <span className="sr-only" role="status">
        {seconds > 0 ? t('Seats held for {{count}} more minutes', { count: minutes }) : t('The hold has ended')}
      </span>
    </p>
  )
}
