import { t } from 'i18next'
import { useState } from 'react'
import { setToken } from '../api.js'
import { formatTime } from '../format.js'
import { useFetch } from '../hooks.js'
import { forgetTickets } from '../offline.js'
import { toast } from '../toast.js'
import { Button } from './Button.jsx'
import { ConfirmDialog } from './Dialog.jsx'
import Icon from './Icon.jsx'

/** Asks first. On a page that needs a login, RequireLogin then shows the login page. */
export default function LogoutButton({ className }) {
  const [asking, setAsking] = useState(false)
  return (
    <>
      <Button className={className} title={t('Log out')} onClick={() => setAsking(true)}><Icon name="logout" /> <span>{t('Log out')}</span></Button>
      {asking && <LogoutDialog onClose={() => setAsking(false)} />}
    </>
  )
}

function LogoutDialog({ onClose }) {
  const bookings = useFetch('/me/bookings')
  const [now] = useState(() => new Date().toISOString())
  const held = bookings.data?.filter((booking) => booking.status === 'HELD' && booking.holdExpiresAt > now) ?? []

  function logOut() {
    forgetTickets()
    setToken(null)
    toast(t('You’re logged out.'))
  }

  return (
    <ConfirmDialog title={t('Log out of CinemaKo?')} action={t('Log out')} onConfirm={logOut} onClose={onClose}>
      <div role="status">
        {held.map((booking) => (
          <p key={booking.id} className="notice">
            {t('You’re still holding {{seats}} for {{title}}. Log in again and pay before {{time}}, or the seats go back on sale.',
              { seats: booking.seats.map((seat) => seat.label).join(', '), title: booking.movieTitle, time: formatTime(booking.holdExpiresAt) })}
          </p>
        ))}
      </div>
      {held.length === 0 && <p>{t('Your bookings and tickets stay in your account.')}</p>}
    </ConfirmDialog>
  )
}
