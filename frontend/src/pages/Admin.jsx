import { useRef, useState } from 'react'
import { NavLink, useParams } from 'react-router'
import { api } from '../api.js'
import { Button } from '../components/Button.jsx'
import BookingSummary from '../components/BookingSummary.jsx'
import Field from '../components/Field.jsx'
import Status from '../components/Status.jsx'
import { formatDuration, formatShort, formatTime, price, toLocalInput } from '../format.js'
import { useAction, useFetch, useUser } from '../hooks.js'

const SECTIONS = {
  movies: ['Films', Movies],
  showtimes: ['Showtimes', Showtimes],
  events: ['Events', Events],
  requests: ['Hall requests', Requests],
  tickets: ['Check tickets', Tickets],
}

export default function Admin() {
  const { section = 'movies' } = useParams()
  const user = useUser()
  if (!user?.isAdmin) return <div className="page"><h1>This page is for staff</h1><p>Log in with an admin account to open it.</p></div>
  const Section = SECTIONS[section]?.[1]
  return (
    <div className="page">
      <title>Admin | CinemaKo</title>
      <h1>Admin</h1>
      <nav className="tabs" aria-label="Admin sections">
        {Object.entries(SECTIONS).map(([key, [name]]) => (
          <NavLink key={key} to={`/admin/${key}`} className={key === section ? 'active' : ''}>{name}</NavLink>
        ))}
      </nav>
      {Section ? <Section /> : <p>This section doesn’t exist.</p>}
    </div>
  )
}

const optional = (value) => value.trim() || null
const toIso = (value) => new Date(value).toISOString()

function Movies() {
  return (
    <Editor
      path="/admin/movies" noun="film"
      describe={(movie) => [movie.title, `${movie.genre}, ${formatDuration(movie.durationMinutes)}`]}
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

function Showtimes() {
  const movies = useFetch('/movies')
  const halls = useFetch('/halls')
  if (!movies.data) return <Status of={movies} />
  if (!halls.data) return <Status of={halls} />
  return (
    <Editor
      path="/admin/showtimes" noun="showtime"
      describe={(s) => [s.movieTitle, `${formatShort(s.startsAt)}, ${s.hallName}, ${price(s.basePrice)}`]}
      fields={[
        { name: 'movieId', label: 'Film', type: 'select', options: movies.data.map((m) => [m.id, m.title]), required: true, parse: Number },
        { name: 'hallId', label: 'Hall', type: 'select', options: halls.data.map((h) => [h.id, h.name]), required: true, parse: Number },
        { name: 'startsAt', label: 'Starts', type: 'datetime-local', required: true, parse: toIso, format: toLocalInput },
        { name: 'basePrice', label: 'Standard seat price', type: 'number', min: 0.01, max: 999999, step: 0.01, required: true, parse: Number },
      ]}
    />
  )
}

function Events() {
  const halls = useFetch('/halls')
  if (!halls.data) return <Status of={halls} />
  return (
    <Editor
      path="/admin/events" noun="event"
      describe={(e) => [e.title, `${formatShort(e.startsAt)}${e.hallName ? `, ${e.hallName}` : ''}`]}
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

/** List, create, edit and delete for one kind of record. */
function Editor({ path, noun, describe, fields }) {
  const list = useFetch(path)
  const [editing, setEditing] = useState(null) // a record, {} for a new one, or null
  const opener = useRef(null)

  const save = useAction(async (form) => {
    const body = Object.fromEntries(fields.map(({ name, parse = (v) => v }) => [name, parse(form.get(name))]))
    await api(editing.id ? `${path}/${editing.id}` : path, { method: editing.id ? 'PUT' : 'POST', body })
    close()
    list.reload()
  })
  const remove = useAction(async (record) => {
    await api(`${path}/${record.id}`, { method: 'DELETE' })
    list.reload()
  })

  function open(record, button) {
    opener.current = button
    setEditing(record)
  }
  function close() {
    setEditing(null)
    opener.current?.focus()
  }

  return (
    <div className="editor">
      <div>
        <Button className="primary" onClick={(e) => open({}, e.currentTarget)}>{`Add ${noun}`}</Button>
        {remove.error && <p className="notice error" role="alert">{remove.error}</p>}
        <Status of={list} />
        {list.data?.length === 0 && <p>{`No ${noun}s yet.`}</p>}
        <ul className="records">
          {list.data?.map((record) => {
            const [title, details] = describe(record)
            return (
              <li key={record.id}>
                <div><strong>{title}</strong><p className="quiet">{details}</p></div>
                <Button aria-label={`Edit ${title}, ${details}`} onClick={(e) => open(record, e.currentTarget)}>Edit</Button>
                <Button aria-label={`Delete ${title}, ${details}`} disabled={remove.busy}
                  onClick={() => window.confirm(`Delete ${title} (${details})?`) && remove.run(record)}>Delete</Button>
              </li>
            )
          })}
        </ul>
      </div>
      {editing && (
        <form key={editing.id ?? 'new'} aria-label={editing.id ? `Edit ${noun}` : `Add ${noun}`}
          onSubmit={(event) => { event.preventDefault(); save.run(new FormData(event.target)) }}>
          <h2>{editing.id ? `Edit ${noun}` : `Add ${noun}`}</h2>
          {/* oxlint-disable-next-line no-unused-vars -- parse isn't for the form control */}
          {fields.map(({ parse, format = (v) => v, ...field }, index) => (
            <Field key={field.name} {...field} autoFocus={index === 0}
              defaultValue={editing[field.name] == null ? undefined : format(editing[field.name])} />
          ))}
          {save.error && <p className="notice error" role="alert">{save.error}</p>}
          <div className="actions">
            <Button type="submit" className="primary" disabled={save.busy}>{`Save ${noun}`}</Button>
            <Button onClick={close}>Cancel</Button>
          </div>
        </form>
      )}
    </div>
  )
}

function Requests() {
  const requests = useFetch('/admin/hall-requests')
  const decide = useAction(async (id, decision) => {
    await api(`/admin/hall-requests/${id}/${decision}`, { method: 'POST' })
    requests.reload()
  })
  return (
    <>
      <p className="quiet">Approving a request blocks the hall for that time. It can’t be undone.</p>
      <Status of={requests} />
      {decide.error && <p className="notice error" role="alert">{decide.error}</p>}
      {requests.data?.length === 0 && <p>No requests yet.</p>}
      <ul className="records">
        {requests.data?.map((r) => (
          <li key={r.id}>
            <div>
              <strong>{r.hallName}, {r.guestCount} guests</strong>
              <p className="quiet">{formatShort(r.startsAt)} to {formatTime(r.endsAt)}, from {r.email}</p>
              {r.message && <p>{r.message}</p>}
            </div>
            {r.status === 'PENDING' ? (
              <>
                <Button disabled={decide.busy} aria-label={`Approve request from ${r.email}`} onClick={() => decide.run(r.id, 'approve')}>Approve</Button>
                <Button disabled={decide.busy} aria-label={`Reject request from ${r.email}`} onClick={() => decide.run(r.id, 'reject')}>Reject</Button>
              </>
            ) : <p>{r.status === 'APPROVED' ? 'Approved' : 'Rejected'}</p>}
          </li>
        ))}
      </ul>
    </>
  )
}

function Tickets() {
  const [accepted, setAccepted] = useState(null)
  const verify = useAction(async (formElement) => {
    setAccepted(null)
    const token = new FormData(formElement).get('token').trim()
    setAccepted(await api('/admin/tickets/verify', { method: 'POST', body: { token } }))
    formElement.reset()
  })
  return (
    <div className="check-ticket">
      <form onSubmit={(event) => { event.preventDefault(); verify.run(event.target) }}>
        <Field label="Ticket code" name="token" maxLength={200} autoComplete="off" hint="Paste the text from the scanned QR code" required />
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
