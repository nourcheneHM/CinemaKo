import { useState } from 'react'
import { api } from '../../api.js'
import { Poster } from '../../components/Artwork.jsx'
import BookingSummary from '../../components/BookingSummary.jsx'
import { Button } from '../../components/Button.jsx'
import DataTable from '../../components/DataTable.jsx'
import Dialog, { ConfirmDialog } from '../../components/Dialog.jsx'
import Field from '../../components/Field.jsx'
import Status, { Empty } from '../../components/Status.jsx'
import { formatDate, formatDuration, formatShort, formatTime, price, STATUS_NAMES, toLocalInput } from '../../format.js'
import { useAction, useFetch } from '../../hooks.js'
import { toast } from '../../toast.js'

const optional = (value) => value.trim() || null
const toIso = (value) => new Date(value).toISOString()

export function Movies() {
  return (
    <Editor
      path="/admin/movies" title="Movies" noun="film" icon="film" startSort={{ index: 0 }} nameOf={(movie) => movie.title}
      columns={[
        { label: 'Title', value: (m) => m.title, show: (m) => <span className="cell-film"><Poster movie={m} /><strong>{m.title}</strong></span> },
        { label: 'Genre', value: (m) => m.genre },
        { label: 'Length', value: (m) => m.durationMinutes, text: (m) => formatDuration(m.durationMinutes) },
        { label: 'In the cinema from', value: (m) => m.releaseDate, text: (m) => m.releaseDate && formatDate(m.releaseDate) },
      ]}
      fields={[
        { name: 'title', label: 'Title', maxLength: 200, required: true },
        { name: 'description', label: 'Description', type: 'textarea', maxLength: 5000, required: true },
        { name: 'genre', label: 'Genre', maxLength: 50, required: true },
        { name: 'durationMinutes', label: 'Length in minutes', type: 'number', min: 1, max: 600, required: true, parse: Number },
        { name: 'trailerUrl', label: 'Trailer link (optional)', type: 'url', pattern: 'https://.*', maxLength: 500, hint: 'A YouTube link starting with https://', parse: optional },
        { name: 'posterUrl', label: 'Poster link (optional)', type: 'url', pattern: 'https://.*', maxLength: 500, hint: 'Left empty, the TMDB poster is used', parse: optional },
        { name: 'releaseDate', label: 'In the cinema from (optional)', type: 'date', hint: 'Shown under “Coming soon” until there are showtimes', parse: optional },
        { name: 'tmdbId', label: 'TMDB number (optional)', type: 'number', min: 1, step: 1, hint: 'Only if the wrong poster was found: the number in the film’s address on themoviedb.org', parse: (v) => (v ? Number(v) : null) },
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
      path="/admin/showtimes" title="Showtimes" noun="showtime" icon="clock" startSort={{ index: 1, down: true }} nameOf={(s) => `${s.movieTitle}, ${formatShort(s.startsAt)}`}
      columns={[
        { label: 'Film', value: (s) => s.movieTitle, show: (s) => <strong>{s.movieTitle}</strong> },
        { label: 'Starts', value: (s) => s.startsAt, text: (s) => formatShort(s.startsAt) },
        { label: 'Hall', value: (s) => s.hallName },
        { label: 'Standard seat', value: (s) => s.basePrice, text: (s) => price(s.basePrice) },
      ]}
      fields={[
        { name: 'movieId', label: 'Film', type: 'select', options: movies.data.map((m) => [m.id, m.title]), required: true, parse: Number },
        { name: 'hallId', label: 'Hall', type: 'select', options: halls.data.map((h) => [h.id, h.name]), required: true, parse: Number },
        { name: 'startsAt', label: 'Starts', type: 'datetime-local', required: true, parse: toIso, format: toLocalInput },
        { name: 'basePrice', label: 'Standard seat price', type: 'number', min: 0.01, max: 999999, step: 0.01, required: true, parse: Number },
      ]}
    />
  )
}

export function Events() {
  const halls = useFetch('/halls')
  if (!halls.data) return <Status of={halls} />
  return (
    <Editor
      path="/admin/events" title="Events" noun="event" icon="calendar" startSort={{ index: 1, down: true }} nameOf={(e) => e.title}
      columns={[
        { label: 'Title', value: (e) => e.title, show: (e) => <strong>{e.title}</strong> },
        { label: 'Starts', value: (e) => e.startsAt, text: (e) => formatShort(e.startsAt) },
        { label: 'Hall', value: (e) => e.hallName, text: (e) => e.hallName ?? 'Somewhere else' },
      ]}
      fields={[
        { name: 'title', label: 'Title', maxLength: 200, required: true },
        { name: 'description', label: 'Description', type: 'textarea', maxLength: 5000, required: true },
        { name: 'startsAt', label: 'Starts', type: 'datetime-local', required: true, parse: toIso, format: toLocalInput },
        { name: 'hallId', label: 'Hall', type: 'select', options: [['', 'Somewhere else'], ...halls.data.map((h) => [h.id, h.name])], parse: (v) => (v ? Number(v) : null) },
        { name: 'imageUrl', label: 'Picture link (optional)', type: 'url', pattern: 'https://.*', maxLength: 500, parse: optional },
      ]}
    />
  )
}

/** List, create, edit and delete for one kind of record. fields make the form, columns the table. */
function Editor({ path, title, noun, icon, nameOf, columns, startSort, fields }) {
  const list = useFetch(path)
  const [editing, setEditing] = useState(null) // a record, {} for a new one, or null
  const [deleting, setDeleting] = useState(null)

  const save = useAction(async (form) => {
    const body = Object.fromEntries(fields.map(({ name, parse = (v) => v }) => [name, parse(form.get(name))]))
    await api(editing.id ? `${path}/${editing.id}` : path, { method: editing.id ? 'PUT' : 'POST', body })
    toast(`The ${noun} is saved.`)
    setEditing(null)
    list.reload()
  })
  const remove = useAction(async () => {
    await api(`${path}/${deleting.id}`, { method: 'DELETE' })
    toast(`The ${noun} is deleted.`)
    setDeleting(null)
    list.reload()
  })
  const add = <Button className="primary" onClick={() => setEditing({})}>{`Add ${noun}`}</Button>

  return (
    <>
      <div className="section-head"><h1>{title}</h1>{add}</div>
      <DataTable list={list} columns={columns} name={title.toLowerCase()} startSort={startSort}
        empty={<Empty icon={icon} title={`No ${noun}s yet`} action={add} />}
        actions={(row) => (
          <>
            <Button aria-label={`Edit ${nameOf(row)}`} onClick={() => setEditing(row)}>Edit</Button>
            <Button aria-label={`Delete ${nameOf(row)}`} onClick={() => setDeleting(row)}>Delete</Button>
          </>
        )} />
      {editing && (
        <Dialog title={editing.id ? `Edit ${noun}` : `Add ${noun}`} className="drawer wide" onClose={() => setEditing(null)}>
          <form onSubmit={(event) => { event.preventDefault(); save.run(new FormData(event.target)) }}>
            {/* oxlint-disable-next-line no-unused-vars -- parse isn't for the form control */}
            {fields.map(({ parse, format = (v) => v, ...field }) => (
              <Field key={field.name} {...field} defaultValue={editing[field.name] == null ? undefined : format(editing[field.name])} />
            ))}
            {save.error && <p className="notice error" role="alert">{save.error}</p>}
            <div className="actions">
              <Button type="submit" className="primary" disabled={save.busy}>{`Save ${noun}`}</Button>
              <Button onClick={() => setEditing(null)}>Cancel</Button>
            </div>
          </form>
        </Dialog>
      )}
      {deleting && (
        <ConfirmDialog title={`Delete this ${noun}?`} action={`Delete ${noun}`} busy={remove.busy} error={remove.error} onConfirm={remove.run} onClose={() => setDeleting(null)}>
          <p><strong>{nameOf(deleting)}</strong> will be gone for good.</p>
        </ConfirmDialog>
      )}
    </>
  )
}

const REQUEST_STATUS = { PENDING: 'Waiting', APPROVED: 'Approved', REJECTED: 'Rejected' }
const tag = (status, names) => <span className={`status ${status}`}>{names[status]}</span>

export function Requests() {
  const requests = useFetch('/admin/hall-requests')
  const [chosen, setChosen] = useState(null) // {request, approve}
  const decide = useAction(async () => {
    await api(`/admin/hall-requests/${chosen.request.id}/${chosen.approve ? 'approve' : 'reject'}`, { method: 'POST' })
    toast(chosen.approve ? 'Approved. The hall is reserved and the customer gets an email.' : 'Rejected. The customer gets an email.')
    setChosen(null)
    requests.reload()
  })
  return (
    <>
      <h1>Hall requests</h1>
      <DataTable list={requests} name="hall requests" startSort={{ index: 0, down: true }}
        empty={<Empty icon="hall" title="No requests yet">They arrive here when someone fills in the private hire page.</Empty>}
        columns={[
          { label: 'When', value: (r) => r.startsAt, text: (r) => `${formatShort(r.startsAt)} to ${formatTime(r.endsAt)}` },
          { label: 'Hall', value: (r) => r.hallName },
          { label: 'Guests', value: (r) => r.guestCount },
          { label: 'From', long: true, value: (r) => r.email },
          { label: 'Message', value: (r) => r.message },
          { label: 'Status', value: (r) => REQUEST_STATUS[r.status], show: (r) => tag(r.status, REQUEST_STATUS) },
        ]}
        actions={(request) => request.status === 'PENDING' && (
          <>
            <Button aria-label={`Approve the request from ${request.email}`} onClick={() => setChosen({ request, approve: true })}>Approve</Button>
            <Button aria-label={`Reject the request from ${request.email}`} onClick={() => setChosen({ request, approve: false })}>Reject</Button>
          </>
        )} />
      {chosen && (
        <ConfirmDialog title={chosen.approve ? 'Approve this request?' : 'Reject this request?'} action={chosen.approve ? 'Approve' : 'Reject'}
          busy={decide.busy} error={decide.error} onConfirm={decide.run} onClose={() => setChosen(null)}>
          <p>
            {chosen.request.hallName}, {formatShort(chosen.request.startsAt)} to {formatTime(chosen.request.endsAt)}.
            {' '}{chosen.approve && 'The hall is blocked for that time. '}The customer is told by email, and it can’t be undone.
          </p>
        </ConfirmDialog>
      )}
    </>
  )
}

export function Bookings() {
  const bookings = useFetch('/admin/bookings')
  return (
    <>
      <h1>Bookings</h1>
      <DataTable list={bookings} name="bookings" startSort={{ index: 0, down: true }}
        empty={<Empty icon="list" title="No bookings yet">They appear here as soon as someone holds a seat.</Empty>}
        columns={[
          { label: 'Number', value: (b) => b.id },
          { label: 'Customer', long: true, value: (b) => b.email, text: (b) => (b.email.endsWith('@deleted.invalid') ? 'Deleted account' : b.email) },
          { label: 'Film', value: (b) => b.movieTitle, show: (b) => <strong>{b.movieTitle}</strong> },
          { label: 'Starts', value: (b) => b.startsAt, text: (b) => `${formatShort(b.startsAt)}, ${b.hallName}` },
          { label: 'Seats', value: (b) => b.seats },
          { label: 'Status', value: (b) => STATUS_NAMES[b.status], text: (b) => STATUS_NAMES[b.status] + (b.ticketUsedAt ? ', ticket used' : ''), show: (b) => tag(b.status, STATUS_NAMES) },
          { label: 'Total', value: (b) => b.total, text: (b) => price(b.total) },
        ]} />
    </>
  )
}

export function Tickets() {
  const [accepted, setAccepted] = useState(null)
  const verify = useAction(async (formElement) => {
    setAccepted(null)
    const token = new FormData(formElement).get('token').trim()
    setAccepted(await api('/admin/tickets/verify', { method: 'POST', body: { token } }))
    formElement.reset()
  })
  return (
    <div className="check-ticket">
      <h1>Scan tickets</h1>
      <p className="quiet">Each ticket works once. A USB scanner types the code and presses Enter by itself; you can also paste it.</p>
      <form onSubmit={(event) => { event.preventDefault(); verify.run(event.target) }}>
        <Field label="Ticket code" name="token" maxLength={200} autoComplete="off" autoFocus required />
        <Button type="submit" className="primary" disabled={verify.busy}>Check ticket</Button>
      </form>
      {verify.error && <p className="notice error" role="alert">{verify.error}</p>}
      {accepted && (
        <div className="notice good" role="status">
          <p><strong>Valid ticket, now marked as used.</strong> Check that the film and time match this showing.</p>
          <BookingSummary booking={accepted} />
        </div>
      )}
    </div>
  )
}
