import { useEffect, useRef, useState } from 'react'
import { NavLink, useParams } from 'react-router'
import { api, setToken } from '../api.js'
import { BadgeGuide, BadgeRow } from '../components/Badges.jsx'
import BookingList from '../components/BookingList.jsx'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import { Button } from '../components/Button.jsx'
import Calendar from '../components/Calendar.jsx'
import Diary from '../components/Diary.jsx'
import { ConfirmDialog } from '../components/Dialog.jsx'
import Dialog from '../components/Dialog.jsx'
import Field from '../components/Field.jsx'
import HireList from '../components/HireList.jsx'
import LogoutButton from '../components/LogoutButton.jsx'
import NewPassword from '../components/NewPassword.jsx'
import PasswordInput from '../components/PasswordInput.jsx'
import Status, { Skeleton } from '../components/Status.jsx'
import { useAction, useFetch } from '../hooks.js'
import { toast } from '../toast.js'
import { NotFound } from './Errors.jsx'

const TABS = {
  profile: ['Profile', Profile],
  calendar: ['My cinema week', Calendar],
  diary: ['Films I’ve seen', Diary],
  bookings: ['Bookings', BookingList],
  requests: ['My requests', HireList],
  security: ['Security', Security],
}
const LANGUAGES = [['en', 'English'], ['fr', 'Français'], ['ar', 'العربية']]
const CurrentPassword = () => <PasswordInput label="Current password" name="currentPassword" autoComplete="current-password" />

export default function Account() {
  const { tab = 'profile' } = useParams()
  const tabs = useRef(null)
  // On a phone the tabs are wider than the screen
  useEffect(() => {
    const link = tabs.current?.querySelector('.active')
    if (link) tabs.current.scrollLeft = link.offsetLeft - tabs.current.offsetLeft - 64
  }, [tab])
  if (!Object.hasOwn(TABS, tab)) return <NotFound />
  const [name, Tab] = TABS[tab]
  return (
    <div className="page account">
      <title>{`${name} | CinemaKo`}</title>
      <Breadcrumbs trail={[['Home', '/'], ['Account', '/account']]} page={name} />
      <div className="section-head"><h1>Your account</h1><LogoutButton /></div>
      <nav className="tabs" ref={tabs} aria-label="Account sections">
        {Object.entries(TABS).map(([key, [label]]) => (
          <NavLink key={key} to={`/account/${key}`} className={key === tab ? 'active' : ''} aria-current={key === tab ? 'page' : undefined}>{label}</NavLink>
        ))}
      </nav>
      <Tab />
    </div>
  )
}

/** One subject: what it is on the left, the form on the right. */
function Setting({ title, about, children }) {
  return <section className="setting"><div><h2>{title}</h2><p className="quiet">{about}</p></div><div>{children}</div></section>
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

function Profile() {
  const profile = useFetch('/me')
  const [pendingEmail, setPendingEmail] = useState(null)
  if (!profile.data) return <Status of={profile} />
  const { name, phone, language, email } = profile.data
  return (
    <>
      <MemberCard name={name} />
      <Setting title="About you" about="Your name and phone are optional. You can empty them at any time.">
        <Form path="/me" method="PUT" button="Save profile" then={() => { toast('Your profile is saved.'); profile.reload() }}
          toBody={(body) => ({ ...body, name: body.name.trim() || null, phone: body.phone.trim() || null })}>
          <Field label="Name (optional)" name="name" autoComplete="name" maxLength={100} defaultValue={name ?? ''} />
          <Field label="Phone (optional)" name="phone" type="tel" autoComplete="tel" maxLength={20} pattern="\+?[0-9 \(\)\-]{6,19}"
            title="Digits and spaces, with an optional + in front" defaultValue={phone ?? ''} />
          <Field label="Preferred language" name="language" type="select" options={LANGUAGES} defaultValue={language}
            hint="The website and our emails are in English for now. We’ll switch to your language when it’s ready." />
        </Form>
      </Setting>
      <Setting title="Email" about={<>You log in with <strong>{email}</strong>, and your tickets go there.</>}>
        {pendingEmail ? (
          <div className="notice good" role="status">
            <p>We sent a link to <strong>{pendingEmail}</strong>. Open it within 30 minutes to finish. Until then, nothing changes.</p>
            <Button onClick={() => setPendingEmail(null)}>Use another address</Button>
          </div>
        ) : (
          <Form path="/me/email" button="Send the confirmation link" then={(element) => setPendingEmail(element.newEmail.value)}>
            <Field label="New email" name="newEmail" type="email" autoComplete="email" maxLength={254} required />
            <CurrentPassword />
          </Form>
        )}
      </Setting>
    </>
  )
}

function MemberCard({ name }) {
  const loyalty = useFetch('/me/loyalty')
  const seen = useFetch('/me/diary').data
  if (!loyalty.data) return <Status of={loyalty}><Skeleton className="skeleton-card" /></Status>
  const { memberNumber, points, freeSnackPoints } = loyalty.data
  return (
    <section className="member" aria-labelledby="member">
      <div className="member-card">
        <h2 id="member" className="display">Member card</h2>
        <p className="member-points"><strong className="display">{points}</strong> {points === 1 ? 'point' : 'points'}</p>
        <p>{name ?? 'CinemaKo member'}<br />No. {memberNumber}</p>
        {seen && <BadgeRow seen={seen} />}
      </div>
      <div className="member-text">
        <p>You get 1 point for every dinar you pay. {freeSnackPoints} points buy a free snack, which you choose while you book.</p>
        <progress max={freeSnackPoints} value={Math.min(points, freeSnackPoints)} aria-label="Points towards a free snack" />
        <p className="quiet" aria-live="polite">
          {points >= freeSnackPoints ? 'You have enough for a free snack.' : `${freeSnackPoints - points} more to your next free snack.`}
        </p>
        {seen && <BadgeGuide seen={seen} />}
      </div>
    </section>
  )
}

/** Every login has just ended on the server. RequireLogin then shows the login page. */
function leave(message) {
  setToken(null)
  toast(message)
}

function Security() {
  const [asking, setAsking] = useState(null)
  const endAll = useAction(async () => {
    await api('/me/logout-all', { method: 'POST' })
    leave('You’re logged out on every device.')
  })
  return (
    <>
      <Setting title="Password" about="Changing it logs you out on every device, this one included, and we email you about it.">
        <Form path="/me/password" button="Change password" then={() => leave('Your password is changed. Log in with the new one.')}>
          <CurrentPassword />
          <NewPassword />
        </Form>
      </Setting>
      <Setting title="Devices" about="Lost a phone, or used someone else’s computer? End every login at once.">
        <Button onClick={() => setAsking('devices')}>Log out of all devices</Button>
      </Setting>
      <Setting title="Delete account" about="Your name, email and phone are erased. Tickets you already paid for stay valid, but you’ll only have them in your email.">
        <Button className="danger" onClick={() => setAsking('delete')}>Delete my account</Button>
      </Setting>
      {asking === 'devices' && (
        <ConfirmDialog title="Log out of all devices?" action="Log out everywhere" busy={endAll.busy} error={endAll.error} onConfirm={endAll.run} onClose={() => setAsking(null)}>
          <p>You’ll have to log in again, on this device too.</p>
        </ConfirmDialog>
      )}
      {asking === 'delete' && (
        <Dialog title="Delete your account?" onClose={() => setAsking(null)}>
          <p>This can’t be undone. Seats you’re holding are released. We keep paid bookings for our accounts, without your details.</p>
          <Form path="/me/delete" button="Delete my account" then={() => leave('Your account is deleted.')}>
            <CurrentPassword />
            <Field label="Type DELETE to confirm" name="confirmation" autoComplete="off" pattern="DELETE" title="DELETE, in capital letters" required />
          </Form>
        </Dialog>
      )}
    </>
  )
}
