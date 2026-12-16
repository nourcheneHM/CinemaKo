import i18next, { t } from 'i18next'
import { useEffect, useState } from 'react'
import { Trans } from 'react-i18next'
import { useLocation } from 'react-router'
import { api, setToken } from '../../api.js'
import { Button } from '../../components/Button.jsx'
import Dialog, { ConfirmDialog } from '../../components/Dialog.jsx'
import Field from '../../components/Field.jsx'
import NewPassword from '../../components/NewPassword.jsx'
import PasswordInput from '../../components/PasswordInput.jsx'
import Status from '../../components/Status.jsx'
import { useAction } from '../../hooks.js'
import { LANGUAGES, mark } from '../../i18n.js'
import { forgetTickets } from '../../offline.js'
import { changePreferences, useTheme } from '../../preferences.js'
import { toast } from '../../toast.js'

const THEMES = [['system', mark('Same as my device')], ['light', mark('Light')], ['dark', mark('Dark')]]
const CurrentPassword = () => <PasswordInput label={t('Current password')} name="currentPassword" autoComplete="current-password" />

export default function Settings({ profile }) {
  const { hash } = useLocation()
  const isLoaded = !!profile.data
  // The link in the email about a new address goes to #security
  useEffect(() => {
    if (isLoaded && hash) document.getElementById(hash.slice(1))?.scrollIntoView()
  }, [isLoaded, hash])
  if (!isLoaded) return <Status of={profile} />
  return <><Profile profile={profile} /><Display /><Security /></>
}

/** One subject: what it is on the left, the form on the right. */
function Setting({ id, title, about, children }) {
  return <section className="setting" id={id}><div><h2>{title}</h2><p className="quiet">{about}</p></div><div>{children}</div></section>
}

/** A form that posts its fields as JSON. then runs after it worked. */
function Form({ path, method = 'POST', button, then, toBody = (body) => body, children }) {
  const submit = useAction(async (element) => {
    await api(path, { method, body: toBody(Object.fromEntries(new FormData(element))) })
    then(element)
  })
  return (
    <form onSubmit={(event) => { event.preventDefault(); submit.run(event.target) }}>
      {children}
      {submit.error && <p className="notice error" role="alert">{submit.error}</p>}
      <Button type="submit" className="primary" disabled={submit.busy}>{button}</Button>
    </form>
  )
}

function Profile({ profile }) {
  const [pendingEmail, setPendingEmail] = useState(null)
  const { name, phone, email } = profile.data
  return (
    <>
      <Setting title={t('About you')} about={t('Your name and phone are optional. You can empty them at any time.')}>
        <Form path="/me" method="PUT" button={t('Save profile')} then={() => { toast(t('Your profile is saved.')); profile.reload() }}
          toBody={(body) => ({ ...body, name: body.name.trim() || null, phone: body.phone.trim() || null })}>
          <Field label={t('Name (optional)')} name="name" autoComplete="name" maxLength={100} defaultValue={name ?? ''} />
          <Field label={t('Phone (optional)')} name="phone" type="tel" autoComplete="tel" maxLength={20} pattern="\+?[0-9 \(\)\-]{6,19}"
            title={t('Digits and spaces, with an optional + in front')} defaultValue={phone ?? ''} />
        </Form>
      </Setting>
      <Setting title={t('Email')} about={<Trans i18nKey="You log in with <b>{{email}}</b>, and your tickets go there." values={{ email }} components={{ b: <strong /> }} />}>
        {pendingEmail ? (
          <div className="notice good" role="status">
            <p><Trans i18nKey="We sent a link to <b>{{email}}</b>. Open it within 30 minutes to finish. Until then, nothing changes." values={{ email: pendingEmail }} components={{ b: <strong /> }} /></p>
            <Button onClick={() => setPendingEmail(null)}>{t('Use another address')}</Button>
          </div>
        ) : (
          <Form path="/me/email" button={t('Send the confirmation link')} then={(element) => setPendingEmail(element.newEmail.value)}>
            <Field label={t('New email')} name="newEmail" type="email" autoComplete="email" maxLength={254} required />
            <CurrentPassword />
          </Form>
        )}
      </Setting>
    </>
  )
}

/** The same as the switches at the top of the page, plus following the device. Saved at once. */
function Display() {
  const [theme] = useTheme()
  return (
    <Setting title={t('Language and colours')} about={t('Emails, invoices and calendar files come in this language too.')}>
      <form>
        <Field label={t('Language')} type="select" options={LANGUAGES} value={i18next.language} onChange={(event) => changePreferences({ language: event.target.value })} />
        <Field label={t('Colours')} type="select" options={THEMES.map(([value, name]) => [value, t(name)])} value={theme} onChange={(event) => changePreferences({ theme: event.target.value })} />
      </form>
    </Setting>
  )
}

/** Every login has just ended on the server. RequireLogin then shows the login page. */
function leave(message) {
  forgetTickets()
  setToken(null)
  toast(message)
}

function Security() {
  const [asking, setAsking] = useState(null)
  const endAll = useAction(async () => {
    await api('/me/logout-all', { method: 'POST' })
    leave(t('You’re logged out on every device.'))
  })
  return (
    <>
      <Setting id="security" title={t('Password')} about={t('Changing it logs you out on every device, this one included, and we email you about it.')}>
        <Form path="/me/password" button={t('Change password')} then={() => leave(t('Your password is changed. Log in with the new one.'))}>
          <CurrentPassword />
          <NewPassword />
        </Form>
      </Setting>
      <Setting title={t('Devices')} about={t('Lost a phone, or used someone else’s computer? End every login at once.')}>
        <Button onClick={() => setAsking('devices')}>{t('Log out of all devices')}</Button>
      </Setting>
      <Setting title={t('Delete account')} about={t('Your name, email and phone are erased. Tickets you already paid for stay valid, but you’ll only have them in your email.')}>
        <Button className="danger" onClick={() => setAsking('delete')}>{t('Delete my account')}</Button>
      </Setting>
      {asking === 'devices' && (
        <ConfirmDialog title={t('Log out of all devices?')} action={t('Log out everywhere')} busy={endAll.busy} error={endAll.error} onConfirm={endAll.run} onClose={() => setAsking(null)}>
          <p>{t('You’ll have to log in again, on this device too.')}</p>
        </ConfirmDialog>
      )}
      {asking === 'delete' && (
        <Dialog title={t('Delete your account?')} onClose={() => setAsking(null)}>
          <p>{t('This can’t be undone. Seats you’re holding are released. We keep paid bookings for our accounts, without your details.')}</p>
          <Form path="/me/delete" button={t('Delete my account')} then={() => leave(t('Your account is deleted.'))}>
            <CurrentPassword />
            <Field label={t('Type DELETE to confirm')} name="confirmation" autoComplete="off" pattern="DELETE" title={t('DELETE, in capital letters')} required />
          </Form>
        </Dialog>
      )}
    </>
  )
}
