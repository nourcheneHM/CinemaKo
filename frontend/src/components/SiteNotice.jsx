import { t } from 'i18next'
import { useEffect } from 'react'
import { Link } from 'react-router'
import { api } from '../api.js'
import { useAction, useFetch, useUser } from '../hooks.js'
import { savedTickets, useOnline } from '../offline.js'
import { toast } from '../toast.js'
import { Button } from './Button.jsx'

/** Above every page: no connection, or an email address that isn't confirmed yet. */
export default function SiteNotice() {
  const user = useUser()
  const online = useOnline()
  if (!online) {
    return (
      <p className="site-notice" role="status">
        {t('You’re offline.')} {savedTickets().length > 0 && <Link to="/me/tickets">{t('Open your saved tickets')}</Link>}
      </p>
    )
  }
  return user && <Unconfirmed />
}

function Unconfirmed() {
  const { data, reload } = useFetch('/me')
  const isConfirmed = data?.emailVerified !== false
  const send = useAction(async () => {
    await api('/me/verify-email', { method: 'POST' })
    toast(t('The link is on its way to {{email}}.', { email: data.email }))
  })
  // The link opens in another tab. Coming back here from there, the notice should be gone.
  useEffect(() => {
    if (isConfirmed) return
    const check = () => document.visibilityState === 'visible' && reload()
    document.addEventListener('visibilitychange', check)
    return () => document.removeEventListener('visibilitychange', check)
  }, [isConfirmed, reload])
  if (isConfirmed) return null
  return (
    <p className="site-notice" role="status">
      <span>{send.error ?? t('Confirm your email to book: open the link we sent to {{email}}.', { email: data.email })}</span>
      <Button className="link" disabled={send.busy} onClick={send.run}>{t('Send it again')}</Button>
    </p>
  )
}
