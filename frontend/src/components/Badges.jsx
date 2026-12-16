import { t } from 'i18next'
import { BADGES } from '../diary.js'
import Icon from './Icon.jsx'

/** On the member card. */
export function BadgeRow({ seen }) {
  return (
    <ul className="badges" aria-label={t('Badges')}>
      {BADGES.map(({ name, icon, earned }) => (
        <li key={name} className={earned(seen) ? 'is-earned' : ''} title={t(name)}>
          <Icon name={icon} /><span className="sr-only">{t(name)}, {earned(seen) ? t('earned') : t('not earned yet')}</span>
        </li>
      ))}
    </ul>
  )
}

export function BadgeGuide({ seen }) {
  return (
    <ul className="badge-guide">
      {BADGES.map(({ name, how, icon, earned }) => (
        <li key={name} className={earned(seen) ? 'is-earned' : ''}>
          <span className="badge-seal"><Icon name={icon} /></span>
          <p><strong>{t(name)}</strong>{earned(seen) && <span className="gold">, {t('earned')}</span>}<br /><span className="quiet">{t(how)}</span></p>
        </li>
      ))}
    </ul>
  )
}
