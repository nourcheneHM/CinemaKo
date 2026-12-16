import { useState } from 'react'
import { Button, ButtonLink } from '../../components/Button.jsx'
import Dialog from '../../components/Dialog.jsx'
import Status, { Skeleton } from '../../components/Status.jsx'
import { customerName, formatRange, formatTime } from '../../format.js'
import { useFetch } from '../../hooks.js'
import { layoutWeek, monday } from '../../schedule.js'
import Decision from './Decision.jsx'

const KINDS = { SHOWTIME: 'Showtime', EVENT: 'Event', PRIVATE: 'Private hire' }
const dayName = new Intl.DateTimeFormat('en-GB', { weekday: 'short', day: 'numeric', month: 'short' })
const weekName = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'long', year: 'numeric' })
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
      <h1>Schedule</h1>
      <div className="schedule-tools">
        <div className="switch" role="group" aria-label="Hall">
          {halls.data?.map((h) => <Button key={h.id} aria-pressed={h === hall} onClick={() => setHallId(h.id)}>{h.name}</Button>)}
        </div>
        <div className="actions">
          <Button onClick={() => setWeek(week - 1)}>Earlier</Button>
          <Button disabled={week === 0} onClick={() => setWeek(0)}>This week</Button>
          <Button onClick={() => setWeek(week + 1)}>Later</Button>
        </div>
      </div>
      <h2 aria-live="polite">Week of {weekName.format(start)}</h2>
      <ul className="schedule-legend" aria-label="Colours">
        {Object.entries(KINDS).map(([kind, name]) => <li key={kind}><span className={`swatch ${kind}`} />{name}</li>)}
      </ul>
      <Status of={halls} />
      <Status of={schedule} loading="Loading the schedule…"><Skeleton className="skeleton-hall" /></Status>
      {hall && schedule.data && <Week blocks={blocks} start={start} now={now} onOpen={setOpen} />}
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
          <section key={date} className="week-day" aria-label={dayName.format(date)}>
            <h3 className={isToday ? 'gold' : undefined}>{dayName.format(date)}{isToday && <span className="sr-only"> (today)</span>}</h3>
            <ul>
              {parts.map(({ block, from, to }) => (
                <li key={block.kind + block.id} style={{ '--from': from - first, '--length': to - from }}>
                  <button type="button" className={`block ${block.kind}`} title={`${formatTime(block.startsAt)} ${titleOf(block)}`} onClick={() => onOpen(block)}>
                    <span>{formatTime(block.startsAt)} to {formatTime(block.endsAt)}</span>
                    <strong>{titleOf(block)}</strong>
                    {block.kind !== 'SHOWTIME' && <span>{KINDS[block.kind]}</span>}
                  </button>
                </li>
              ))}
            </ul>
            {parts.length === 0 && <p className="quiet week-free">Free</p>}
          </section>
        )
      })}
    </div>
  )
}

function Details({ block, now, onClose, onCancel }) {
  const { request } = block
  const rows = [['When', formatRange(block.startsAt, block.endsAt)], ['Hall', block.hallName],
    ...(request
      ? [['Customer', customerName(request)], ['Email', request.name && request.email], ['Guests', request.guestCount], ['Their message', request.message], ['Our note', request.adminNote]]
      : [['Sold', `${block.soldSeats} of ${block.capacity} seats`]])]
  return (
    <Dialog title={request ? 'Private hire' : block.title} onClose={onClose}>
      <dl className="details">
        {rows.filter(([, value]) => value).map(([name, value]) => <div key={name}><dt>{name}</dt><dd>{value}</dd></div>)}
      </dl>
      <div className="actions end">
        {request
          ? new Date(block.startsAt) > now && <Button className="danger" onClick={onCancel}>Cancel this hire</Button>
          : <ButtonLink to={block.kind === 'EVENT' ? '/admin/events' : '/admin/showtimes'}>{block.kind === 'EVENT' ? 'Go to events' : 'Go to showtimes'}</ButtonLink>}
        <Button onClick={onClose}>Close</Button>
      </div>
    </Dialog>
  )
}
