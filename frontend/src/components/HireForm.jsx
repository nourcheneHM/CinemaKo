import { useState } from 'react'
import { api } from '../api.js'
import { toLocalInput } from '../format.js'
import { useAction, useFetch } from '../hooks.js'
import { Button } from './Button.jsx'
import Field from './Field.jsx'
import Status from './Status.jsx'

export default function HireForm({ onSent }) {
  const halls = useFetch('/halls')
  const [now] = useState(() => toLocalInput(new Date().toISOString()))
  const submit = useAction(async (form) => {
    await api('/hall-requests', {
      method: 'POST',
      body: {
        hallId: Number(form.get('hallId')),
        startsAt: new Date(form.get('startsAt')).toISOString(),
        endsAt: new Date(form.get('endsAt')).toISOString(),
        guestCount: Number(form.get('guestCount')),
        message: form.get('message') || null,
      },
    })
    onSent()
  })

  if (!halls.data) return <Status of={halls} />
  return (
    <form onSubmit={(event) => { event.preventDefault(); submit.run(new FormData(event.target)) }}>
      <Field label="Hall" name="hallId" type="select" required
        options={halls.data.map((hall) => [hall.id, `${hall.name}, ${hall.capacity} seats`])} />
      <Field label="Starts" name="startsAt" type="datetime-local" min={now} required />
      <Field label="Ends" name="endsAt" type="datetime-local" min={now} required />
      <Field label="Number of guests" name="guestCount" type="number" min={1} max={1000} required />
      <Field label="What are you planning? (optional)" name="message" type="textarea" maxLength={2000} />
      {submit.error && <p className="notice error" role="alert">{submit.error}</p>}
      <Button type="submit" className="primary" disabled={submit.busy}>Send request</Button>
    </form>
  )
}
