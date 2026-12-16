import { api } from '../../api.js'
import { ConfirmDialog } from '../../components/Dialog.jsx'
import Field from '../../components/Field.jsx'
import { customerName, formatRange } from '../../format.js'
import { useAction } from '../../hooks.js'
import { toast } from '../../toast.js'
import { useState } from 'react'

const DECISIONS = {
  approve: ['Approve this request?', 'Approve', 'The hall is blocked for that time.', 'Approved. The hall is reserved and the customer gets an email.'],
  reject: ['Reject this request?', 'Reject', 'This can’t be undone.', 'Rejected. The customer gets an email.'],
  cancel: ['Cancel this private hire?', 'Cancel the hire', 'The hall is free again at once. This can’t be undone.', 'Cancelled. The hall is free and the customer gets an email.'],
}

/** Answers a hall request, or cancels an approved one, with a note for the customer. onDone runs after it worked. */
export default function Decision({ request, decision, onDone, onClose }) {
  const [title, action, effect, done] = DECISIONS[decision]
  const [note, setNote] = useState('')
  const decide = useAction(async () => {
    await api(`/admin/hall-requests/${request.id}/${decision}`, { method: 'POST', body: { note } })
    toast(done)
    onDone()
  })
  return (
    <ConfirmDialog title={title} action={action} keep="Back" busy={decide.busy} error={decide.error} onConfirm={decide.run} onClose={onClose}>
      <p><strong>{customerName(request)}</strong>, {request.hallName}, {formatRange(request.startsAt, request.endsAt)}. {effect}</p>
      <Field label="Note to the customer (optional)" type="textarea" maxLength={1000} value={note} onChange={(event) => setNote(event.target.value)}
        hint="It goes into the email, and they see it under My requests" />
    </ConfirmDialog>
  )
}
