import { t } from 'i18next'
import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { api, setToken } from '../api.js'
import { Button, ButtonLink } from '../components/Button.jsx'
import Field from '../components/Field.jsx'
import NewPassword from '../components/NewPassword.jsx'
import { useAction } from '../hooks.js'
import { toast } from '../toast.js'

// The secret in an emailed link comes after the #, so it is never sent to a server by itself
const useLinkToken = () => useLocation().hash.slice(1)

function Card({ title, children }) {
  return <div className="login"><div className="panel"><title>{`${title} | CinemaKo`}</title><h1>{title}</h1>{children}</div></div>
}

export function ForgotPassword() {
  const [sentTo, setSentTo] = useState(null)
  const send = useAction(async (form) => {
    await api('/auth/forgot-password', { method: 'POST', body: { email: form.get('email') } })
    setSentTo(form.get('email'))
  })
  if (sentTo) {
    return (
      <Card title={t('Check your email')}>
        <p role="status">{t('If {{email}} has a CinemaKo account, a link to choose a new password is on its way. It works for 30 minutes.', { email: sentTo })}</p>
        <p className="quiet">{t('Nothing after a few minutes? Look in your spam folder, or check the address.')}</p>
        <Button onClick={() => setSentTo(null)}>{t('Try another address')}</Button>
      </Card>
    )
  }
  return (
    <Card title={t('Forgot your password?')}>
      <p>{t('Enter the email of your account and we’ll send you a link to choose a new one.')}</p>
      <form onSubmit={(event) => { event.preventDefault(); send.run(new FormData(event.target)) }}>
        <Field label={t('Email')} name="email" type="email" autoComplete="email" maxLength={254} required />
        {send.error && <p className="notice error" role="alert">{send.error}</p>}
        <Button type="submit" className="primary" disabled={send.busy}>{t('Send the link')}</Button>
      </form>
      <p><Link to="/login">{t('Back to log in')}</Link></p>
    </Card>
  )
}

export function ResetPassword() {
  const token = useLinkToken()
  const navigate = useNavigate()
  const save = useAction(async (form) => {
    await api('/auth/reset-password', { method: 'POST', body: { token, ...Object.fromEntries(form) } })
    setToken(null)
    toast(t('Your password is changed. Log in with the new one.'))
    navigate('/login')
  })
  if (!token) return <BadLink />
  return (
    <Card title={t('Choose a new password')}>
      <form onSubmit={(event) => { event.preventDefault(); save.run(new FormData(event.target)) }}>
        <NewPassword />
        {save.error && <p className="notice error" role="alert">{save.error}</p>}
        <Button type="submit" className="primary" disabled={save.busy}>{t('Save the new password')}</Button>
      </form>
      <p><Link to="/forgot-password">{t('Send me a new link')}</Link></p>
    </Card>
  )
}

/** Needs a click, because some mail programs open every link to check it. */
export function ConfirmEmail() {
  const token = useLinkToken()
  const [done, setDone] = useState(false)
  const confirm = useAction(async () => {
    await api('/auth/confirm-email', { method: 'POST', body: { token } })
    setDone(true)
  })
  if (done) {
    return (
      <Card title={t('Your new email is confirmed')}>
        <p role="status">{t('Use it from now on to log in. Tickets and invoices go there too.')}</p>
        <ButtonLink className="primary" to="/me/settings">{t('Go to my settings')}</ButtonLink>
      </Card>
    )
  }
  if (!token) return <BadLink />
  return (
    <Card title={t('Confirm your new email')}>
      <p>{t('From then on you log in with this address, and your tickets are sent there.')}</p>
      {confirm.error && <p className="notice error" role="alert">{confirm.error}</p>}
      <Button className="primary" disabled={confirm.busy} onClick={confirm.run}>{t('Use this address')}</Button>
    </Card>
  )
}

const BadLink = () => (
  <Card title={t('This link isn’t complete')}>
    <p>{t('Open it again from the email, or copy the whole address into your browser.')}</p>
    <ButtonLink to="/">{t('Go to the home page')}</ButtonLink>
  </Card>
)
