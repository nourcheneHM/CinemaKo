import { t } from 'i18next'
import { Button } from './Button.jsx'
import Icon from './Icon.jsx'

/** Loading and error states for a useFetch result. Shows nothing once there is data. children is the skeleton. */
export default function Status({ of: { data, error, reload }, loading = t('Loading…'), children = <Skeleton lines={3} /> }) {
  if (data !== undefined) return null
  if (!error) return <div role="status"><span className="sr-only">{loading}</span>{children}</div>
  return (
    <div className="notice error" role="alert">
      <p>{error.message}</p>
      <Button onClick={reload}>{t('Try again')}</Button>
    </div>
  )
}

export function Skeleton({ className = '', lines = 1 }) {
  return Array.from({ length: lines }, (_, i) => <div key={i} className={`skeleton ${className}`} />)
}

/** Says why there is nothing here, and what to do about it. */
export function Empty({ icon, title, action, children }) {
  return (
    <div className="empty">
      <Icon name={icon} />
      <h2>{title}</h2>
      {children && <p className="quiet">{children}</p>}
      {action}
    </div>
  )
}

export function PosterSkeletons() {
  return <div className="rail-track"><Skeleton className="skeleton-poster" lines={6} /></div>
}
