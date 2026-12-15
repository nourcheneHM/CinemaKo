import { Button } from './Button.jsx'

/** Loading and error states for a useFetch result. Shows nothing once there is data. children is the skeleton. */
export default function Status({ of: { data, error, reload }, loading = 'Loading…', children = <Skeleton lines={3} /> }) {
  if (data !== undefined) return null
  if (!error) return <div role="status"><span className="sr-only">{loading}</span>{children}</div>
  return (
    <div className="notice error" role="alert">
      <p>{error.message}</p>
      <Button onClick={reload}>Try again</Button>
    </div>
  )
}

export function Skeleton({ className = '', lines = 1 }) {
  return Array.from({ length: lines }, (_, i) => <div key={i} className={`skeleton ${className}`} />)
}

export function PosterSkeletons() {
  return <div className="rail-track"><Skeleton className="skeleton-poster" lines={6} /></div>
}
