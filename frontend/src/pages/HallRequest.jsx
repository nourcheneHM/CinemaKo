import { useState } from 'react'
import { api } from '../api.js'
import { Button, ButtonLink } from '../components/Button.jsx'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import Field from '../components/Field.jsx'
import Status from '../components/Status.jsx'
import { toLocalInput } from '../format.js'
import { useAction, useFetch } from '../hooks.js'

export default function HallRequest() {
  const halls = useFetch('/halls')
  const [sent, setSent] = useState(false)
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
    setSent(true)
  })

  if (sent) {
    return (
      <div className="page narrow">
        <h1 role="status">Request sent</h1>
        <p>Our team will check whether the hall is free and answer by email. You can follow the request, or cancel it, under My requests.</p>
        <div className="actions">
          <ButtonLink className="primary" to="/account/requests">See my requests</ButtonLink>
          <Button onClick={() => setSent(false)}>Request another date</Button>
        </div>
      </div>
    )
  }
  return (
    <div className="page split">
      <title>Private hire | CinemaKo</title>
      <div className="split-intro">
        <Breadcrumbs page="Private hire" />
        <h1 className="display">The whole hall, just for you</h1>
        <p>For birthdays, premieres or talks. Tell us when, and how many people are coming. We check the hall and answer by email.</p>
        <dl className="hall-facts">
          {halls.data?.map((hall) => <div key={hall.id}><dt>{hall.name}</dt><dd><strong className="display">{hall.capacity}</strong> seats</dd></div>)}
        </dl>
      </div>
      <div className="panel">
      <Status of={halls} />
      {halls.data && (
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
      )}
      </div>
    </div>
  )
}
