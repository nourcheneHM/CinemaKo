import { t } from 'i18next'
import { useState } from 'react'
import { Button, ButtonLink } from '../../components/Button.jsx'
import Dialog from '../../components/Dialog.jsx'
import Status, { Empty, Skeleton } from '../../components/Status.jsx'
import { customerName, dateFormat, formatRange, formatTime } from '../../format.js'
import { useFetch } from '../../hooks.js'
import { mark } from '../../i18n.js'
import { layoutWeek, monday } from '../../schedule.js'
import Decision from './Decision.jsx'

const KINDS = { SHOWTIME: mark('Showtime'), EVENT: mark('Event'), PRIVATE: mark('Private hire') }
const dayName = (date) => dateFormat({ weekday: 'short', day: 'numeric', month: 'short' }).format(date)
const titleOf = (block) => block.title ?? customerName(block.request)

export default function Schedule({ requests }) {
  const [now] = useState(() => new Date())
  const [week, setWeek] = useState(0) // from the current one
  const [hallId, setHallId] = useState(null)
  const [open, setOpen] = useState(null) // the block whose details are shown
  const [cancelling, setCancelling] = useState(null)
  const start = monday(now, week)
  const halls = useFetch('/halls')
  const schedule = useFetch(`/admin/schedule?from=${start.toISOString()}&to=${monday(start, 1).toISOString()}`)
  const hall = halls.data?.find((h) => h.id === hallId) ?? halls.data?.[0]
  const blocks = schedule.data?.filter((block) => block.hallId === hall?.id) ?? []

  return (
    <>
      <h1>{t('Schedule')}</h1>
      <div className="schedule-tools">
        <div className="switch" role="group" aria-label={t('Hall')}>
          {halls.data?.map((h) => <Button key={h.id} aria-pressed={h === hall} onClick={() => setHallId(h.id)}>{h.name}</Button>)}
        </div>
        <div className="actions">
          <Button onClick={() => setWeek(week - 1)}>{t('Earlier')}</Button>
          <Button disabled={week === 0} onClick={() => setWeek(0)}>{t('This week')}</Button>
          <Button onClick={() => setWeek(week + 1)}>{t('Later')}</Button>
        </div>
      </div>
      <h2 aria-live="polite">{t('Week of {{date}}', { date: dateFormat({ day: 'numeric', month: 'long', year: 'numeric' }).format(start) })}</h2>
      <ul className="schedule-legend" aria-label={t('Colours')}>
        {Object.entries(KINDS).map(([kind, name]) => <li key={kind}><span className={`swatch ${kind}`} />{t(name)}</li>)}
      </ul>
      <Status of={halls} />
      <Status of={schedule} loading={t('Loading the schedule…')}><Skeleton className="skeleton-hall" /></Status>
      {hall && schedule.data && blocks.length === 0 && (
        <Empty icon="calendar" title={t('Nothing in {{hall}} this week', { hall: hall.name })} action={<ButtonLink className="primary" to="/admin/showtimes">{t('Plan a showtime')}</ButtonLink>} />
      )}
      {blocks.length > 0 && <Week blocks={blocks} start={start} now={now} onOpen={setOpen} />}
      {open && <Details block={open} now={now} onClose={() => setOpen(null)} onCancel={() => { setCancelling(open.request); setOpen(null) }} />}
      {cancelling && (
        <Decision request={cancelling} decision="cancel" onClose={() => setCancelling(null)}
          onDone={() => { setCancelling(null); schedule.reload(); requests.reload() }} />
      )}
    </>
  )
}

/** Side by side with a scale of hours; on small screens simply one day after the other. */
function Week({ blocks, start, now, onOpen }) {
  const { days, first, last } = layoutWeek(blocks, start)
  return (
    <div className="week" style={{ '--hours': last - first }}>
      <div className="week-hours" aria-hidden="true">
        {Array.from({ length: last - first }, (_, i) => <span key={i} style={{ '--from': i }}>{String(first + i).padStart(2, '0')}:00</span>)}
      </div>
      {days.map(({ date, parts }) => {
        const isToday = date.toDateString() === now.toDateString()
        return (
          <section key={date} className="week-day" aria-label={dayName(date)}>
            <h3 className={isToday ? 'gold' : undefined}>{dayName(date)}{isToday && <span className="sr-only"> ({t('today')})</span>}</h3>
            <ul>
              {parts.map(({ block, from, to }) => (
                <li key={block.kind + block.id} style={{ '--from': from - first, '--length': to - from }}>
                  <button type="button" className={`block ${block.kind}`} title={`${formatTime(block.startsAt)} ${titleOf(block)}`} onClick={() => onOpen(block)}>
                    <span>{t('{{from}} to {{to}}', { from: formatTime(block.startsAt), to: formatTime(block.endsAt) })}</span>
                    <strong>{titleOf(block)}</strong>
                    {block.kind !== 'SHOWTIME' && <span>{t(KINDS[block.kind])}</span>}
                  </button>
                </li>
              ))}
            </ul>
            {parts.length === 0 && <p className="quiet week-free">{t('Free')}</p>}
          </section>
        )
      })}
    </div>
  )
}

function Details({ block, now, onClose, onCancel }) {
  const { request } = block
  const rows = [[t('When'), formatRange(block.startsAt, block.endsAt)], [t('Hall'), block.hallName],
    ...(request
      ? [[t('Customer'), customerName(request)], [t('Email'), request.name && request.email], [t('Guests'), request.guestCount], [t('Their message'), request.message], [t('Our note'), request.adminNote]]
      : [[t('Sold'), t('{{sold}} of {{capacity}} seats', { sold: block.soldSeats, capacity: block.capacity })]])]
  return (
    <Dialog title={request ? t('Private hire') : block.title} onClose={onClose}>
      <dl className="details">
        {rows.filter(([, value]) => value).map(([name, value]) => <div key={name}><dt>{name}</dt><dd>{value}</dd></div>)}
      </dl>
      <div className="actions end">
        {request
          ? new Date(block.startsAt) > now && <Button className="danger" onClick={onCancel}>{t('Cancel this hire')}</Button>
          : <ButtonLink to={block.kind === 'EVENT' ? '/admin/events' : '/admin/showtimes'}>{block.kind === 'EVENT' ? t('Go to events') : t('Go to showtimes')}</ButtonLink>}
        <Button onClick={onClose}>{t('Close')}</Button>
      </div>
    </Dialog>
  )
}
