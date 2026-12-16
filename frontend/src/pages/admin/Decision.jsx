import { t } from 'i18next'
import { useState } from 'react'
import { api } from '../../api.js'
import { ConfirmDialog } from '../../components/Dialog.jsx'
import Field from '../../components/Field.jsx'
import { customerName, formatRange } from '../../format.js'
import { useAction } from '../../hooks.js'
import { comma, mark } from '../../i18n.js'
import { toast } from '../../toast.js'

const DECISIONS = {
  approve: [mark('Approve this request?'), mark('Approve'), mark('The hall is blocked for that time.'), mark('Approved. The hall is reserved and the customer gets an email.')],
  reject: [mark('Reject this request?'), mark('Reject'), mark('This can’t be undone.'), mark('Rejected. The customer gets an email.')],
  cancel: [mark('Cancel this private hire?'), mark('Cancel the hire'), mark('The hall is free again at once. This can’t be undone.'), mark('Cancelled. The hall is free and the customer gets an email.')],
}

/** Answers a hall request, or cancels an approved one, with a note for the customer. onDone runs after it worked. */
export default function Decision({ request, decision, onDone, onClose }) {
  const [title, action, effect, done] = DECISIONS[decision]
  const [note, setNote] = useState('')
  const decide = useAction(async () => {
    await api(`/admin/hall-requests/${request.id}/${decision}`, { method: 'POST', body: { note } })
    toast(t(done))
    onDone()
  })
  return (
    <ConfirmDialog title={t(title)} action={t(action)} keep={t('Back')} busy={decide.busy} error={decide.error} onConfirm={decide.run} onClose={onClose}>
      <p><strong>{customerName(request)}</strong>{comma()}{request.hallName}{comma()}{formatRange(request.startsAt, request.endsAt)}. {t(effect)}</p>
      <Field label={t('Note to the customer (optional)')} type="textarea" maxLength={1000} value={note} onChange={(event) => setNote(event.target.value)}
        hint={t('It goes into the email, and they see it under Private hire')} />
    </ConfirmDialog>
  )
}
