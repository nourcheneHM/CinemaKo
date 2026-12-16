import { t } from 'i18next'
import { useState } from 'react'
import { api, API_URL } from '../api.js'
import { useAction, useFetch } from '../hooks.js'
import { toast } from '../toast.js'
import { Button } from './Button.jsx'
import Dialog from './Dialog.jsx'
import Field from './Field.jsx'
import Icon from './Icon.jsx'
import Status from './Status.jsx'

/** A private address for the calendar app on their phone, which then follows every new booking by itself. */
export default function CalendarLink() {
  const [isOpen, setIsOpen] = useState(false)
  return (
    <>
      <Button onClick={() => setIsOpen(true)}><Icon name="calendar" /> {t('Follow in my calendar app')}</Button>
      {isOpen && <LinkDialog onClose={() => setIsOpen(false)} />}
    </>
  )
}

function LinkDialog({ onClose }) {
  const link = useFetch('/me/calendar-link')
  const change = useAction(async (method, message) => {
    await api('/me/calendar-link', { method })
    if (message) toast(message)
    link.reload()
  })
  const path = link.data?.path
  const url = path && `${API_URL || window.location.origin}${path}`
  return (
    <Dialog title={t('Your week in your calendar app')} onClose={onClose}>
      <p>{t('Paid bookings and private hires appear there by themselves, and so do changes.')}</p>
      <Status of={link} />
      {change.error && <p className="notice error" role="alert">{change.error}</p>}
      {link.data && !path && <Button className="primary" disabled={change.busy} onClick={() => change.run('POST')}>{t('Create my private link')}</Button>}
      {path && (
        <>
          <Field label={t('Your private link')} value={url} readOnly dir="ltr" onFocus={(event) => event.target.select()}
            hint={t('Whoever has this link can see your plans, so don’t share it.')} />
          <div className="actions">
            {/* webcal: is the address calendar apps have registered for */}
            <a className="button primary" href={url.replace(/^https?/, 'webcal')}>{t('Open my calendar app')}</a>
            <Button onClick={async () => { await navigator.clipboard.writeText(url); toast(t('The link is copied.')) }}>{t('Copy the link')}</Button>
          </div>
          <p className="quiet">{t('In Google Calendar: “Other calendars”, then “From URL”.')}</p>
          <div className="actions">
            <Button disabled={change.busy} onClick={() => change.run('POST', t('You have a new link. The old one has stopped working.'))}>{t('Replace the link')}</Button>
            <Button className="danger" disabled={change.busy} onClick={() => change.run('DELETE', t('The link has stopped working.'))}>{t('Switch it off')}</Button>
          </div>
        </>
      )}
    </Dialog>
  )
}
