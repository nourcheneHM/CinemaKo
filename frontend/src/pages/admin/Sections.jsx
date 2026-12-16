import { t } from 'i18next'
import { useState } from 'react'
import { api } from '../../api.js'
import { Poster } from '../../components/Artwork.jsx'
import BookingSummary from '../../components/BookingSummary.jsx'
import { Button } from '../../components/Button.jsx'
import DataTable from '../../components/DataTable.jsx'
import Dialog, { ConfirmDialog } from '../../components/Dialog.jsx'
import Field from '../../components/Field.jsx'
import Status, { Empty } from '../../components/Status.jsx'
import { customerName, formatDate, formatDuration, formatRange, formatShort, price, REQUEST_STATUS, STATUS_NAMES, toLocalInput } from '../../format.js'
import { useAction, useFetch } from '../../hooks.js'
import { comma, mark, stored } from '../../i18n.js'
import { MOODS } from '../../moods.js'
import { toast } from '../../toast.js'
import Decision from './Decision.jsx'

const optional = (value) => value.trim() || null
const optionalNumber = (value) => (value ? Number(value) : null)
const toIso = (value) => new Date(value).toISOString()

export function Movies() {
  return (
    <Editor
      path="/admin/movies" title={t('Movies')} icon="film" startSort={{ index: 0 }} nameOf={(movie) => movie.title}
      columns={[
        { label: t('Title'), value: (m) => m.title, show: (m) => <span className="cell-film"><Poster movie={m} /><strong>{m.title}</strong></span> },
        { label: t('Genre'), value: (m) => m.genre },
        { label: t('Length'), value: (m) => m.durationMinutes, text: (m) => formatDuration(m.durationMinutes) },
        { label: t('In the cinema from'), value: (m) => m.releaseDate, text: (m) => m.releaseDate && formatDate(m.releaseDate) },
      ]}
      fields={[
        { name: 'title', label: t('Title'), maxLength: 200, required: true },
        { name: 'description', label: t('Description'), type: 'textarea', maxLength: 5000, required: true },
        { name: 'genre', label: t('Genre'), maxLength: 50, required: true },
        { name: 'durationMinutes', label: t('Length in minutes'), type: 'number', min: 1, max: 600, required: true, parse: Number },
        { name: 'moods', label: t('Moods'), type: 'checks', options: Object.entries(MOODS).map(([mood, [name]]) => [mood, t(name)]), hint: t('For the mood filter on the films page') },
        { name: 'trailerUrl', label: t('Trailer link (optional)'), type: 'url', pattern: 'https://.*', maxLength: 500, hint: t('A YouTube link starting with https://'), parse: optional },
        { name: 'posterUrl', label: t('Poster link (optional)'), type: 'url', pattern: 'https://.*', maxLength: 500, hint: t('Left empty, the TMDB poster is used'), parse: optional },
        { name: 'releaseDate', label: t('In the cinema from (optional)'), type: 'date', hint: t('Shown under “Coming soon” until there are showtimes'), parse: optional },
        { name: 'tmdbId', label: t('TMDB number (optional)'), type: 'number', min: 1, step: 1, hint: t('Only if the wrong poster was found: the number in the film’s address on themoviedb.org'), parse: optionalNumber },
      ]}
    />
  )
}

export function Showtimes() {
  const movies = useFetch('/movies')
  const halls = useFetch('/halls')
  if (!movies.data) return <Status of={movies} />
  if (!halls.data) return <Status of={halls} />
  return (
    <Editor
      path="/admin/showtimes" title={t('Showtimes')} icon="clock" startSort={{ index: 1, down: true }} nameOf={(s) => `${s.movieTitle}, ${formatShort(s.startsAt)}`}
      columns={[
        { label: t('Film'), value: (s) => s.movieTitle, show: (s) => <strong>{s.movieTitle}</strong> },
        { label: t('Starts'), value: (s) => s.startsAt, text: (s) => formatShort(s.startsAt) },
        { label: t('Hall'), value: (s) => s.hallName },
        { label: t('Standard seat'), value: (s) => s.basePrice, text: (s) => price(s.basePrice) },
      ]}
      fields={[
        { name: 'movieId', label: t('Film'), type: 'select', options: movies.data.map((m) => [m.id, m.title]), required: true, parse: Number },
        { name: 'hallId', label: t('Hall'), type: 'select', options: halls.data.map((h) => [h.id, h.name]), required: true, parse: Number },
        { name: 'startsAt', label: t('Starts'), type: 'datetime-local', required: true, parse: toIso, format: toLocalInput },
        { name: 'basePrice', label: t('Standard seat price'), type: 'number', min: 0.01, max: 999999, step: 0.01, required: true, parse: Number },
      ]}
    />
  )
}

export function Events() {
  const halls = useFetch('/halls')
  if (!halls.data) return <Status of={halls} />
  return (
    <Editor
      path="/admin/events" title={t('Events')} icon="calendar" startSort={{ index: 1, down: true }} nameOf={(e) => e.title}
      columns={[
        { label: t('Title'), value: (e) => e.title, show: (e) => <strong>{e.title}</strong> },
        { label: t('Starts'), value: (e) => e.startsAt, text: (e) => formatShort(e.startsAt) },
        { label: t('Hall'), value: (e) => e.hallName, text: (e) => e.hallName ?? t('Somewhere else') },
        { label: t('Standard seat'), value: (e) => e.basePrice, text: (e) => (e.basePrice == null ? t('No seats sold') : price(e.basePrice)) },
      ]}
      fields={[
        { name: 'title', label: t('Title'), maxLength: 200, required: true },
        { name: 'description', label: t('Description'), type: 'textarea', maxLength: 5000, required: true },
        { name: 'startsAt', label: t('Starts'), type: 'datetime-local', required: true, parse: toIso, format: toLocalInput },
        { name: 'hallId', label: t('Hall'), type: 'select', options: [['', t('Somewhere else')], ...halls.data.map((h) => [h.id, h.name])], parse: optionalNumber, hint: t('In a hall, people choose and pay for seats like for a film') },
        { name: 'durationMinutes', label: t('Length in minutes'), type: 'number', min: 1, max: 600, parse: optionalNumber, hint: t('Needed in a hall') },
        { name: 'basePrice', label: t('Standard seat price'), type: 'number', min: 0.01, max: 999999, step: 0.01, parse: optionalNumber, hint: t('Needed in a hall') },
        { name: 'imageUrl', label: t('Picture link (optional)'), type: 'url', pattern: 'https://.*', maxLength: 500, parse: optional },
      ]}
    />
  )
}

const KINDS = { SNACK: mark('Snack'), COMBO: mark('Combo') }

export function Snacks() {
  return (
    <Editor
      path="/admin/snacks" title={t('Snacks')} icon="snack" startSort={{ index: 1, down: true }} nameOf={(s) => s.name}
      columns={[
        { label: t('Name'), value: (s) => s.name, show: (s) => <span className="cell-film">{s.imageUrl && <img src={s.imageUrl} alt="" width="40" height="40" />}<strong>{s.name}</strong></span> },
        { label: t('Kind'), value: (s) => t(KINDS[s.kind]) },
        { label: t('Price'), value: (s) => s.price, text: (s) => price(s.price) },
        { label: t('On the menu'), value: (s) => (s.available ? t('Yes') : t('No')) },
      ]}
      fields={[
        { name: 'name', label: t('Name'), maxLength: 100, required: true },
        { name: 'description', label: t('Description'), maxLength: 300, required: true },
        { name: 'kind', label: t('Kind'), type: 'select', options: Object.entries(KINDS).map(([kind, name]) => [kind, t(name)]), hint: t('Points can buy a snack, not a combo') },
        { name: 'price', label: t('Price'), type: 'number', min: 0.01, max: 9999, step: 0.01, required: true, parse: Number },
        { name: 'imageUrl', label: t('Picture link (optional)'), pattern: '(https:/|/snacks)/[^ ]+', maxLength: 500, hint: t('Starting with https://'), title: t('A link starting with https://'), parse: optional },
        { name: 'available', label: t('On the menu'), type: 'select', options: [['true', t('Yes')], ['false', t('No, sold out for now')]], parse: (v) => v === 'true', format: String },
      ]}
    />
  )
}

export function Codes() {
  return (
    <Editor
      path="/admin/promo-codes" title={t('Promo codes')} icon="gift" nameOf={(c) => c.code}
      columns={[
        { label: t('Code'), value: (c) => c.code, show: (c) => <strong>{c.code}</strong> },
        { label: t('Discount'), value: (c) => c.percent ?? c.amount, text: (c) => (c.percent ? `${c.percent} %` : price(c.amount)) },
        { label: t('Last day'), value: (c) => c.expiresOn, text: (c) => (c.expiresOn ? formatDate(c.expiresOn) : t('No limit')) },
        { label: t('Used'), value: (c) => c.uses, text: (c) => (c.maxUses ? `${c.uses} / ${c.maxUses}` : c.uses) },
      ]}
      fields={[
        { name: 'code', label: t('Code'), pattern: '[A-Za-z0-9\\-]{3,20}', maxLength: 20, required: true, hint: t('3 to 20 letters, digits or hyphens') },
        { name: 'percent', label: t('Percent off'), type: 'number', min: 1, max: 100, step: 1, hint: t('Fill in this one or the next'), parse: optionalNumber },
        { name: 'amount', label: t('Amount off'), type: 'number', min: 0.01, max: 9999, step: 0.01, parse: optionalNumber },
        { name: 'expiresOn', label: t('Last day (optional)'), type: 'date', parse: optional },
        { name: 'maxUses', label: t('How many bookings can use it (optional)'), type: 'number', min: 1, step: 1, parse: optionalNumber },
      ]}
    />
  )
}

const ROLES = { CUSTOMER: mark('Customer'), STAFF: mark('Staff'), ADMIN: mark('Admin') }

export function People() {
  const people = useFetch('/admin/users')
  const [changing, setChanging] = useState(null)
  const isStaff = changing?.role === 'STAFF'
  const change = useAction(async () => {
    await api(`/admin/users/${changing.id}/staff`, { method: 'PUT', body: { staff: !isStaff } })
    toast(isStaff ? t('{{email}} is a customer again.', changing) : t('{{email}} is staff now.', changing))
    setChanging(null)
    people.reload()
  })
  return (
    <>
      <h1>{t('People')}</h1>
      <p className="quiet">{t('Staff can scan tickets and hand out snacks, nothing else.')}</p>
      <DataTable list={people} name={t('People')}
        empty={<Empty icon="user" title={t('Nothing here yet')} />}
        columns={[
          { label: t('Email'), long: true, value: (p) => p.email, show: (p) => <strong>{p.email}</strong> },
          { label: t('Name'), value: (p) => p.name },
          { label: t('Role'), value: (p) => t(ROLES[p.role]) },
          { label: t('Email confirmed'), value: (p) => (p.emailVerified ? t('Yes') : t('No')) },
        ]}
        actions={(person) => person.role !== 'ADMIN' && (
          <Button aria-label={`${person.role === 'STAFF' ? t('Remove from staff') : t('Make staff')}: ${person.email}`} onClick={() => setChanging(person)}>
            {person.role === 'STAFF' ? t('Remove from staff') : t('Make staff')}
          </Button>
        )} />
      {changing && (
        <ConfirmDialog title={isStaff ? t('Remove from staff?') : t('Make this person staff?')} action={isStaff ? t('Remove from staff') : t('Make staff')}
          busy={change.busy} error={change.error} onConfirm={change.run} onClose={() => setChanging(null)}>
          <p><strong>{changing.email}</strong></p>
          <p>{t('They are logged out everywhere, and have the new role when they log in again.')}</p>
        </ConfirmDialog>
      )}
    </>
  )
}

export function Reviews() {
  const reviews = useFetch('/admin/reviews')
  const toggle = useAction(async (review) => {
    await api(`/admin/reviews/${review.id}/hidden`, { method: 'PUT', body: { hidden: !review.hidden } })
    toast(review.hidden ? t('The review is visible again.') : t('The review is hidden.'))
    reviews.reload()
  })
  return (
    <>
      <h1>{t('Reviews')}</h1>
      <p className="quiet">{t('Hidden reviews disappear from the film page and don’t count in its average.')}</p>
      {toggle.error && <p className="notice error" role="alert">{toggle.error}</p>}
      <DataTable list={reviews} name={t('Reviews')} startSort={{ index: 4, down: true }}
        empty={<Empty icon="star" title={t('No reviews yet')}>{t('People can write one after the film they paid for has ended.')}</Empty>}
        columns={[
          { label: t('Film'), value: (r) => r.movieTitle, show: (r) => <strong>{r.movieTitle}</strong> },
          { label: t('Stars'), value: (r) => r.stars },
          { label: t('Review'), long: true, value: (r) => r.text },
          { label: t('From'), long: true, value: (r) => r.email },
          { label: t('Written'), value: (r) => r.createdAt, text: (r) => formatShort(r.createdAt) },
          { label: t('Status'), value: (r) => (r.hidden ? t('Hidden') : t('Visible')) },
        ]}
        actions={(review) => (
          <Button aria-label={`${review.hidden ? t('Show') : t('Hide')}: ${review.movieTitle}, ${review.email}`} disabled={toggle.busy} onClick={() => toggle.run(review)}>
            {review.hidden ? t('Show') : t('Hide')}
          </Button>
        )} />
    </>
  )
}

/** List, create, edit and delete for one kind of record. fields make the form, columns the table. */
function Editor({ path, title, icon, nameOf, columns, startSort, fields }) {
  const list = useFetch(path)
  const [editing, setEditing] = useState(null) // a record, {} for a new one, or null
  const [deleting, setDeleting] = useState(null)

  const save = useAction(async (form) => {
    const body = Object.fromEntries(fields.map(({ name, type, parse = (v) => v }) => [name, type === 'checks' ? form.getAll(name) : parse(form.get(name))]))
    await api(editing.id ? `${path}/${editing.id}` : path, { method: editing.id ? 'PUT' : 'POST', body })
    toast(t('Your changes are saved.'))
    setEditing(null)
    list.reload()
  })
  const remove = useAction(async () => {
    await api(`${path}/${deleting.id}`, { method: 'DELETE' })
    toast(t('Deleted: {{name}}', { name: nameOf(deleting) }))
    setDeleting(null)
    list.reload()
  })
  const add = <Button className="primary" onClick={() => setEditing({})}>{t('Add')}</Button>

  return (
    <>
      <div className="section-head"><h1>{title}</h1>{add}</div>
      <DataTable list={list} columns={columns} name={title} startSort={startSort}
        empty={<Empty icon={icon} title={t('Nothing here yet')} action={add} />}
        actions={(row) => (
          <>
            <Button aria-label={t('Edit {{name}}', { name: nameOf(row) })} onClick={() => setEditing(row)}>{t('Edit')}</Button>
            <Button aria-label={t('Delete {{name}}', { name: nameOf(row) })} onClick={() => setDeleting(row)}>{t('Delete')}</Button>
          </>
        )} />
      {editing && (
        <Dialog title={editing.id ? t('Edit {{name}}', { name: nameOf(editing) }) : `${title}: ${t('Add')}`} className="drawer wide" onClose={() => setEditing(null)}>
          <form onSubmit={(event) => { event.preventDefault(); save.run(new FormData(event.target)) }}>
            {/* oxlint-disable-next-line no-unused-vars -- parse isn't for the form control */}
            {fields.map(({ parse, format = (v) => v, ...field }) => (
              <Field key={field.name} {...field} defaultValue={editing[field.name] == null ? undefined : format(editing[field.name])} />
            ))}
            {save.error && <p className="notice error" role="alert">{save.error}</p>}
            <div className="actions">
              <Button type="submit" className="primary" disabled={save.busy}>{t('Save')}</Button>
              <Button onClick={() => setEditing(null)}>{t('Cancel')}</Button>
            </div>
          </form>
        </Dialog>
      )}
      {deleting && (
        <ConfirmDialog title={t('Delete this for good?')} action={t('Delete')} busy={remove.busy} error={remove.error} onConfirm={remove.run} onClose={() => setDeleting(null)}>
          <p><strong>{nameOf(deleting)}</strong></p>
        </ConfirmDialog>
      )}
    </>
  )
}

const tag = (status, names) => <span className={`status ${status}`}>{t(names[status])}</span>

export function Requests({ requests }) {
  const [chosen, setChosen] = useState(null) // {request, decision}
  const button = (request, decision, text) => (
    <Button aria-label={`${text}: ${customerName(request)}`} onClick={() => setChosen({ request, decision })}>{text}</Button>
  )
  return (
    <>
      <h1>{t('Hall requests')}</h1>
      <DataTable list={requests} name={t('Hall requests')} startSort={{ index: 0, down: true }}
        empty={<Empty icon="hall" title={t('No requests yet')}>{t('They arrive here when someone fills in the private hire page.')}</Empty>}
        columns={[
          { label: t('When'), value: (r) => r.startsAt, text: (r) => formatRange(r.startsAt, r.endsAt) },
          { label: t('Hall'), value: (r) => r.hallName },
          { label: t('Guests'), value: (r) => r.guestCount },
          { label: t('From'), long: true, value: (r) => [r.name, customerName({ email: r.email })].filter(Boolean).join(', ') },
          { label: t('Message'), value: (r) => r.message },
          { label: t('Our note'), value: (r) => r.adminNote },
          { label: t('Status'), value: (r) => t(REQUEST_STATUS[r.status]), show: (r) => tag(r.status, REQUEST_STATUS) },
        ]}
        actions={(request) => (
          <>
            {request.status === 'PENDING' && <>{button(request, 'approve', t('Approve'))}{button(request, 'reject', t('Reject'))}</>}
            {request.status === 'APPROVED' && new Date(request.startsAt) > new Date() && button(request, 'cancel', t('Cancel the hire'))}
          </>
        )} />
      {chosen && (
        <Decision {...chosen} onClose={() => setChosen(null)} onDone={() => { setChosen(null); requests.reload() }} />
      )}
    </>
  )
}

export function Bookings() {
  const bookings = useFetch('/admin/bookings')
  return (
    <>
      <h1>{t('Bookings')}</h1>
      <DataTable list={bookings} name={t('Bookings')} startSort={{ index: 0, down: true }}
        empty={<Empty icon="list" title={t('No bookings yet')}>{t('They appear here as soon as someone holds a seat.')}</Empty>}
        columns={[
          { label: t('Number'), value: (b) => b.id },
          { label: t('Customer'), long: true, value: (b) => b.email, text: customerName },
          { label: t('Film'), value: (b) => b.movieTitle, show: (b) => <strong>{b.movieTitle}</strong> },
          { label: t('Starts'), value: (b) => b.startsAt, text: (b) => `${formatShort(b.startsAt)}${comma()}${b.hallName}` },
          { label: t('Seats'), value: (b) => b.seats },
          { label: t('Status'), value: (b) => t(STATUS_NAMES[b.status]), text: (b) => t(STATUS_NAMES[b.status]) + (b.ticketUsedAt ? `${comma()}${t('ticket used')}` : ''), show: (b) => tag(b.status, STATUS_NAMES) },
          { label: t('Total'), value: (b) => b.total, text: (b) => price(b.total) },
        ]} />
    </>
  )
}

/** A form for one code: typed, pasted or scanned. children(booking) is shown when the server accepts it. */
function CodeForm({ path, name, label, button, children, ...input }) {
  const [accepted, setAccepted] = useState(null)
  const check = useAction(async (element) => {
    setAccepted(null)
    setAccepted(await api(path, { method: 'POST', body: { [name]: element[name].value.trim() } }))
    element.reset()
  })
  return (
    <>
      <form onSubmit={(event) => { event.preventDefault(); check.run(event.target) }}>
        <Field label={label} name={name} autoComplete="off" required {...input} />
        <Button type="submit" className="primary" disabled={check.busy}>{button}</Button>
      </form>
      {check.error && <p className="notice error" role="alert">{check.error}</p>}
      {accepted && <div className="notice good" role="status">{children(accepted)}</div>}
    </>
  )
}

export function Tickets() {
  return (
    <div className="check-ticket">
      <h1>{t('Scan tickets')}</h1>
      <p className="quiet">{t('Each ticket works once. A USB scanner types the code and presses Enter by itself; you can also paste it.')}</p>
      <CodeForm path="/admin/tickets/verify" name="token" label={t('Ticket code')} button={t('Check ticket')} maxLength={200} autoFocus>
        {(booking) => (
          <>
            <p><strong>{t('Valid ticket, now marked as used.')}</strong> {t('Check that the film and time match this showing.')}</p>
            <BookingSummary booking={booking} />
          </>
        )}
      </CodeForm>
      <section aria-labelledby="pickup">
        <h2 id="pickup">{t('Hand out snacks')}</h2>
        <p className="quiet">{t('Type the six-character pickup code on the customer’s ticket. It works once.')}</p>
        <CodeForm path="/admin/snacks/pickup" name="code" label={t('Pickup code')} button={t('Check code')} maxLength={20}>
          {(booking) => (
            <>
              <p><strong>{t('Hand over these snacks.')}</strong> {t('They’re now marked as picked up.')}</p>
              <ul className="pickup-list">{booking.snacks.map((snack, i) => <li key={i}>{stored(snack.name)} × {snack.quantity}</li>)}</ul>
            </>
          )}
        </CodeForm>
      </section>
    </div>
  )
}
