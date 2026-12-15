/** Loading and error states for a useFetch result. Shows nothing once there is data. */
export default function Status({ of: { data, error, reload }, loading = 'Loading…' }) {
  if (data !== undefined) return null
  if (!error) return <p className="quiet" role="status">{loading}</p>
  return (
    <div className="notice error" role="alert">
      <p>{error.message}</p>
      <button type="button" onClick={reload}>Try again</button>
    </div>
  )
}
