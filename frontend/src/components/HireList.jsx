import { useState } from 'react'
import { api } from '../api.js'
import { formatRange, REQUEST_STATUS } from '../format.js'
import { useAction, useFetch } from '../hooks.js'
import { toast } from '../toast.js'
import { Button, ButtonLink } from './Button.jsx'
import { ConfirmDialog } from './Dialog.jsx'
import Status, { Empty, Skeleton } from './Status.jsx'

const canCancel = (request) => request.status === 'PENDING' || (request.status === 'APPROVED' && new Date(request.startsAt) > new Date())

/** The customer's own requests for a private hire. */
export default function HireList() {
  const requests = useFetch('/me/hall-requests')
  const [cancelling, setCancelling] = useState(null)
  const cancel = useAction(async () => {
    await api(`/hall-requests/${cancelling.id}/cancel`, { method: 'POST' })
    toast('Your request is cancelled.')
    setCancelling(null)
    requests.reload()
  })
  return (
    <>
      <Status of={requests} loading="Loading your requests…"><Skeleton className="skeleton-booking" lines={2} /></Status>
      {requests.data?.length === 0 && (
        <Empty icon="hall" title="No requests yet" action={<ButtonLink className="primary" to="/private-hire">Hire a hall</ButtonLink>}>
          Want a hall for yourself? Your requests and our answers appear here.
        </Empty>
      )}
      <ul className="hires">
        {requests.data?.map((request) => (
          <li key={request.id}>
            <div>
              <h2>{request.hallName}</h2>
              <p>{formatRange(request.startsAt, request.endsAt)}</p>
              <p className="quiet">{request.guestCount === 1 ? '1 guest' : `${request.guestCount} guests`}, request {request.id}</p>
              {request.message && <p className="review-text">{request.message}</p>}
            </div>
            <p className={`status ${request.status}`}>{REQUEST_STATUS[request.status]}</p>
            {canCancel(request) && <Button aria-label={`Cancel the request for ${request.hallName}, ${formatRange(request.startsAt, request.endsAt)}`} onClick={() => setCancelling(request)}>Cancel request</Button>}
            {request.adminNote && <div className="notice"><p className="review-text"><strong>Note from us:</strong> {request.adminNote}</p></div>}
          </li>
        ))}
      </ul>
      {requests.data?.length > 0 && <p><ButtonLink to="/private-hire">Send a new request</ButtonLink></p>}
      {cancelling && (
        <ConfirmDialog title="Cancel this request?" action="Cancel request" keep="Keep it" busy={cancel.busy} error={cancel.error} onConfirm={cancel.run} onClose={() => setCancelling(null)}>
          <p>
            <strong>{cancelling.hallName}</strong>, {formatRange(cancelling.startsAt, cancelling.endsAt)}.
            {cancelling.status === 'APPROVED' && ' The hall opens to others at once, so you may not get it back.'}
          </p>
        </ConfirmDialog>
      )}
    </>
  )
}
