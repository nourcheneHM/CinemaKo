import { t } from 'i18next'
import { useState } from 'react'
import { formatRange, REQUEST_STATUS } from '../format.js'
import { toast } from '../toast.js'
import { Button } from './Button.jsx'
import CancelHire from './CancelHire.jsx'
import Dialog from './Dialog.jsx'
import HireForm from './HireForm.jsx'
import Status, { Empty, Skeleton } from './Status.jsx'
import { comma } from '../i18n.js'

const canCancel = (request) => request.status === 'PENDING' || (request.status === 'APPROVED' && new Date(request.startsAt) > new Date())

/** The customer's own requests for a private hire, and a new one. */
export default function HireList({ requests }) {
  const [adding, setAdding] = useState(false)
  const [cancelling, setCancelling] = useState(null)
  return (
    <>
      <Status of={requests} loading={t('Loading your requests…')}><Skeleton className="skeleton-booking" lines={2} /></Status>
      {requests.data?.length === 0 && (
        <Empty icon="hall" title={t('No requests yet')} action={<Button className="primary" onClick={() => setAdding(true)}>{t('Hire a hall')}</Button>}>
          {t('Want a hall for yourself? Your requests and our answers appear here.')}
        </Empty>
      )}
      {requests.data?.length > 0 && <Button className="primary hire-new" onClick={() => setAdding(true)}>{t('New request')}</Button>}
      <ul className="hires">
        {requests.data?.map((request) => (
          <li key={request.id}>
            <div>
              <h2>{request.hallName}</h2>
              <p>{formatRange(request.startsAt, request.endsAt)}</p>
              <p className="quiet">{t('{{count}} guests', { count: request.guestCount })}{comma()}{t('request {{id}}', { id: request.id })}</p>
              {request.message && <p className="review-text">{request.message}</p>}
            </div>
            <p className={`status ${request.status}`}>{t(REQUEST_STATUS[request.status])}</p>
            {canCancel(request) && <Button aria-label={`${t('Cancel request')}: ${request.hallName}, ${formatRange(request.startsAt, request.endsAt)}`} onClick={() => setCancelling(request)}>{t('Cancel request')}</Button>}
            {request.adminNote && <div className="notice"><p className="review-text"><strong>{t('Note from us:')}</strong> {request.adminNote}</p></div>}
          </li>
        ))}
      </ul>
      {adding && (
        <Dialog title={t('Hire a hall')} onClose={() => setAdding(false)}>
          <p>{t('Tell us when, and how many people are coming. We check the hall and answer by email.')}</p>
          <HireForm onSent={() => { setAdding(false); requests.reload(); toast(t('Your request is sent. We’ll answer by email.')) }} />
        </Dialog>
      )}
      {cancelling && <CancelHire request={cancelling} onClose={() => setCancelling(null)} onDone={requests.reload} />}
    </>
  )
}
