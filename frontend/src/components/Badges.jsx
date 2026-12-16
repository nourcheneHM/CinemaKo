import { BADGES } from '../diary.js'
import Icon from './Icon.jsx'

/** On the member card. */
export function BadgeRow({ seen }) {
  return (
    <ul className="badges" aria-label="Badges">
      {BADGES.map(({ name, icon, earned }) => (
        <li key={name} className={earned(seen) ? 'is-earned' : ''} title={name}>
          <Icon name={icon} /><span className="sr-only">{name}, {earned(seen) ? 'earned' : 'not earned yet'}</span>
        </li>
      ))}
    </ul>
  )
}

export function BadgeGuide({ seen }) {
  const count = BADGES.filter(({ earned }) => earned(seen)).length
  return (
    <details className="badge-guide">
      <summary>{count} of {BADGES.length} badges earned</summary>
      <ul>
        {BADGES.map(({ name, how, icon, earned }) => (
          <li key={name}><Icon name={icon} /><p><strong>{name}</strong>{earned(seen) && <span className="gold">, earned</span>}<br />{how}</p></li>
        ))}
      </ul>
    </details>
  )
}
