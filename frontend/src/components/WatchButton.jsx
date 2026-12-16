import { useLocation, useNavigate } from 'react-router'
import { api } from '../api.js'
import { formatDate } from '../format.js'
import { useAction, useFetch, useUser } from '../hooks.js'
import { toast } from '../toast.js'
import { Button } from './Button.jsx'
import Icon from './Icon.jsx'

/** Puts a film on the personal watchlist, or takes it off. */
export default function WatchButton({ movie }) {
  const user = useUser()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const watchlist = useFetch(user ? '/me/watchlist' : null)
  const listed = watchlist.data?.includes(movie.id) ?? false
  const change = useAction(async () => {
    await api(`/me/watchlist/${movie.id}`, { method: listed ? 'DELETE' : 'PUT' })
    const isAhead = movie.releaseDate && new Date(movie.releaseDate) > new Date()
    if (listed) toast(`${movie.title} is off your watchlist.`)
    else toast(`${movie.title} is on your watchlist${isAhead ? `, and in your calendar on ${formatDate(movie.releaseDate)}` : ''}.`)
    watchlist.reload()
  })
  return (
    <>
      <Button aria-pressed={listed} className="watch" disabled={change.busy}
        onClick={() => (user ? change.run() : navigate('/login', { state: { from: pathname } }))}>
        <Icon name="bookmark" /> Want to see it
      </Button>
      {change.error && <p className="notice error" role="alert">{change.error}</p>}
    </>
  )
}
