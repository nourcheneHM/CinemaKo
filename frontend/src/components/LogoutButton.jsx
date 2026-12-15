import { useState } from 'react'
import { setToken } from '../api.js'
import { formatTime } from '../format.js'
import { useFetch } from '../hooks.js'
import { toast } from '../toast.js'
import { Button } from './Button.jsx'
import { ConfirmDialog } from './Dialog.jsx'
import Icon from './Icon.jsx'

/** Asks first. On a page that needs a login, RequireLogin then shows the login page. */
export default function LogoutButton({ className }) {
  const [asking, setAsking] = useState(false)
  return (
    <>
      <Button className={className} title="Log out" onClick={() => setAsking(true)}><Icon name="logout" /> <span>Log out</span></Button>
      {asking && <LogoutDialog onClose={() => setAsking(false)} />}
    </>
  )
}

function LogoutDialog({ onClose }) {
  const bookings = useFetch('/me/bookings')
  const [now] = useState(() => new Date().toISOString())
  const held = bookings.data?.filter((booking) => booking.status === 'HELD' && booking.holdExpiresAt > now) ?? []

  function logOut() {
    setToken(null)
    toast('You’re logged out.')
  }

  return (
    <ConfirmDialog title="Log out of CinemaKo?" action="Log out" onConfirm={logOut} onClose={onClose}>
      <div role="status">
        {held.map((booking) => (
          <p key={booking.id} className="notice">
            You’re still holding {booking.seats.map((seat) => seat.label).join(', ')} for {booking.movieTitle}. Log in again
            and pay before {formatTime(booking.holdExpiresAt)}, or the seats go back on sale.
          </p>
        ))}
      </div>
      {held.length === 0 && <p>Your bookings and tickets stay in your account.</p>}
    </ConfirmDialog>
  )
}
