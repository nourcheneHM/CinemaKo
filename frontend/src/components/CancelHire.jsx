import { t } from 'i18next'
import { api } from '../api.js'
import { formatRange } from '../format.js'
import { useAction } from '../hooks.js'
import { toast } from '../toast.js'
import { ConfirmDialog } from './Dialog.jsx'

/** Asks first, then cancels the customer's own hall request. */
export default function CancelHire({ request, onClose, onDone }) {
  const cancel = useAction(async () => {
    await api(`/hall-requests/${request.id}/cancel`, { method: 'POST' })
    toast(t('Your request is cancelled.'))
    onClose()
    onDone()
  })
  return (
    <ConfirmDialog title={t('Cancel this request?')} action={t('Cancel request')} keep={t('Keep it')} busy={cancel.busy} error={cancel.error} onConfirm={cancel.run} onClose={onClose}>
      <p>
        <strong>{request.hallName}</strong>, {formatRange(request.startsAt, request.endsAt)}.
        {request.status === 'APPROVED' && ` ${t('The hall opens to others at once, so you may not get it back.')}`}
      </p>
    </ConfirmDialog>
  )
}
