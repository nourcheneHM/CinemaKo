import { t } from 'i18next'
import { useState } from 'react'
import { api } from '../api.js'
import { toLocalInput } from '../format.js'
import { useAction, useFetch } from '../hooks.js'
import { Button } from './Button.jsx'
import Field from './Field.jsx'
import Status, { Empty } from './Status.jsx'
import { comma } from '../i18n.js'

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
  if (!halls.data.length) return <Empty icon="hall" title={t('No hall can be hired right now')}>{t('Call or write to us, and we’ll see what is possible.')}</Empty>
  return (
    <form onSubmit={(event) => { event.preventDefault(); submit.run(new FormData(event.target)) }}>
      <Field label={t('Hall')} name="hallId" type="select" required
        options={halls.data.map((hall) => [hall.id, `${hall.name}${comma()}${t('{{count}} seats', { count: hall.capacity })}`])} />
      <Field label={t('Starts')} name="startsAt" type="datetime-local" min={now} required />
      <Field label={t('Ends')} name="endsAt" type="datetime-local" min={now} required />
      <Field label={t('Number of guests')} name="guestCount" type="number" min={1} max={1000} required />
      <Field label={t('What are you planning? (optional)')} name="message" type="textarea" maxLength={2000} />
      {submit.error && <p className="notice error" role="alert">{submit.error}</p>}
      <Button type="submit" className="primary" disabled={submit.busy}>{t('Send request')}</Button>
    </form>
  )
}
