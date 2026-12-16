import { t } from 'i18next'
import { motion } from 'motion/react'
import { useEffect, useRef, useState } from 'react'
import { Trans } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { addDays, addMonths, dayKey, monthDays, parseDay } from '../diary.js'
import { dateFormat, formatDay, formatTime } from '../format.js'
import { useFetch, useProgramme } from '../hooks.js'
import { comma, forward, mark } from '../i18n.js'
import { monday } from '../schedule.js'
import { CONTACT } from '../site.js'
import { toast } from '../toast.js'
import { Poster } from './Artwork.jsx'
import { Button, ButtonLink } from './Button.jsx'
import CalendarLink from './CalendarLink.jsx'
import CancelHire from './CancelHire.jsx'
import Confetti from './Confetti.jsx'
import Dialog from './Dialog.jsx'
import FreeEvenings from './FreeEvenings.jsx'
import Icon from './Icon.jsx'
import PlanCard, { GhostCard } from './PlanCard.jsx'
import Status, { Empty, Skeleton } from './Status.jsx'
import Ticket from './Ticket.jsx'

const KINDS = { BOOKING: mark('Film'), EVENT: mark('Event'), HIRE: mark('Private hire'), WAITLIST: mark('Waitlist'), WATCHLIST: mark('Release on your watchlist') }
const weekday = (day) => dateFormat({ weekday: 'short' }).format(day)
const NEWEST_SEEN = 'newestBookingSeen'

const planName = (plan) => `${t(KINDS[plan.kind])}: ${plan.title ?? plan.hallName}${plan.kind === 'WATCHLIST' ? '' : `, ${formatTime(plan.startsAt)}`}`

/** My week. The day and the view are in the address, so coming back from a film returns here. */
export default function Calendar({ bookings, requests }) {
  const [params, setParams] = useSearchParams()
  const [today] = useState(() => new Date())
  const [direction, setDirection] = useState(0)
  const [ticketId, setTicketId] = useState(null)
  const [cancelling, setCancelling] = useState(null)
  const [party, setParty] = useNewBooking(bookings.data)

  const date = parseDay(params.get('date')) ?? today
  const isMonth = params.get('view') === 'month'
  const start = monday(isMonth ? new Date(date.getFullYear(), date.getMonth(), 1) : date)
  const days = isMonth ? monthDays(date, start) : Array.from({ length: 7 }, (_, i) => addDays(start, i))
  const plans = useFetch(`/me/calendar?from=${start.toISOString()}&to=${addDays(start, days.length).toISOString()}`)
  const byDay = Map.groupBy(plans.data ?? [], (plan) => dayKey(new Date(plan.startsAt)))

  function go(next, toMonth = isMonth) {
    setDirection(Math.sign(next - date))
    setParams({ date: dayKey(next), ...(toMonth && { view: 'month' }) }, { replace: true })
  }
  const move = (by) => go(isMonth ? addMonths(date, by) : addDays(date, by * 7))
  const swipe = useSwipe(move)
  useArrowKeys(move)

  const booking = bookings.data?.find((b) => b.id === ticketId)
  const unit = isMonth ? 'month' : 'week'
  const shared = { days, byDay, today, isLoaded: plans.data !== undefined }
  return (
    <section className="calendar" aria-labelledby="calendar">
      <div className="calendar-head">
        <h2 id="calendar" className="display" aria-live="polite">{isMonth ? dateFormat({ month: 'long', year: 'numeric' }).format(date) : dateFormat({ day: 'numeric', month: 'long' }).formatRange(start, days[6])}</h2>
        <div className="calendar-tools">
          <Button className="round" aria-label={isMonth ? t('Previous month') : t('Previous week')} onClick={() => move(-1)}><Icon name="back" /></Button>
          <Button onClick={() => go(today)}>{t('Today')}</Button>
          <Button className="round is-next" aria-label={isMonth ? t('Next month') : t('Next week')} onClick={() => move(1)}><Icon name="back" /></Button>
        </div>
        <div className="switch" role="group" aria-label={t('View')}>
          <Button aria-pressed={!isMonth} onClick={() => go(date, false)}>{t('Week')}</Button>
          <Button aria-pressed={isMonth} onClick={() => go(date, true)}>{t('Month')}</Button>
        </div>
      </div>
      {plans.error && <Status of={plans} />}
      <div className="calendar-page" {...swipe}>
        <motion.div key={`${unit} ${dayKey(start)}`} initial={{ opacity: 0, x: direction * 48 * forward() }} animate={{ opacity: 1, x: 0 }} transition={{ duration: 0.25, ease: 'easeOut' }}>
          {isMonth ? <Month {...shared} date={date} onOpen={(day) => go(day, false)} />
            : <Week {...shared} cards={{ onTicket: setTicketId, onCancelHire: setCancelling, onChange: plans.reload }} />}
        </motion.div>
      </div>
      {isMonth && plans.data?.length === 0 && (
        <Empty icon="calendar" title={t('Nothing planned this month')} action={<ButtonLink className="primary" to="/movies">{t('Find a film')}</ButtonLink>}>
          {t('Tickets, private hires and films you save appear here.')}
        </Empty>
      )}
      {!isMonth && <FreeEvenings />}
      <CalendarLink />
      <p className="quiet"><Trans i18nKey="Paid tickets can’t be cancelled online. If your plans change, call us on <a>{{phone}}</a>." values={{ phone: CONTACT.phone }}
        components={{ a: <a href={`tel:${CONTACT.phone.replaceAll(' ', '')}`} dir="ltr" /> }} /></p>
      {booking && <Dialog title={t('Your ticket')} className="ticket-dialog" onClose={() => setTicketId(null)}><Ticket booking={booking} /></Dialog>}
      {cancelling && <CancelHire request={{ ...cancelling, status: 'APPROVED' }} onClose={() => setCancelling(null)} onDone={() => { plans.reload(); requests.reload() }} />}
      {party && <Confetti onDone={() => setParty(false)} />}
    </section>
  )
}

function Week({ days, byDay, today, isLoaded, cards }) {
  const programme = useProgramme()
  const [luck] = useState(() => Math.floor(Math.random() * 1000))
  return (
    <ol className="my-week">
      {days.map((day, i) => {
        const key = dayKey(day)
        const isToday = key === dayKey(today)
        const isPast = key < dayKey(today)
        const plans = byDay.get(key) ?? []
        return (
          <li key={key} className={`my-day ${isToday ? 'is-today' : ''} ${isPast && !plans.length ? 'is-past-free' : ''}`}>
            <h3 aria-label={formatDay(day) + (isToday ? `, ${t('today')}` : '')}>
              <span>{isToday ? t('Today') : weekday(day)}</span> <strong className="display">{day.getDate()}</strong>
            </h3>
            {!isLoaded && !isPast && <Skeleton className="skeleton-plan" />}
            {plans.map((plan) => (plan.kind === 'WATCHLIST' ? <GhostCard key={`film ${plan.id}`} plan={plan} />
              : <PlanCard key={`${plan.kind} ${plan.id}`} plan={plan} {...cards} />))}
            {isLoaded && !plans.length && (isPast ? <p className="quiet">{t('Nothing that day')}</p>
              : <Suggestion day={key} films={programme.data?.nowShowing} luck={luck + i} />)}
          </li>
        )
      })}
    </ol>
  )
}

/** A film for a free day: one that plays that day if there is any. */
function Suggestion({ day, films, luck }) {
  const [now] = useState(() => new Date().toISOString())
  const onDay = (film) => film.showtimes.find((showtime) => showtime.startsAt > now && dayKey(new Date(showtime.startsAt)) === day)
  const thatDay = films?.filter(onDay)
  const choice = thatDay?.length ? thatDay : films
  if (!choice?.length) return <p className="quiet">{t('Nothing planned')}</p>
  const film = choice[luck % choice.length]
  const showtime = onDay(film)
  return (
    <Link className="suggestion" to={showtime ? `/movies/${film.id}/showtimes/${showtime.id}` : `/movies/${film.id}`}>
      <Poster movie={film} />
      <span>
        <span className="quiet">{t('Nothing planned. Fancy a film?')}</span>
        <strong>{film.title}{showtime && `${comma()}${formatTime(showtime.startsAt)}`}</strong>
      </span>
    </Link>
  )
}

function Month({ days, byDay, today, date, onOpen }) {
  const grid = useRef(null)
  // One tab stop; the arrow keys move between the days
  const [focused, setFocused] = useState(dayKey(date))
  function onKeyDown(event) {
    const step = { ArrowLeft: -forward(), ArrowRight: forward(), ArrowUp: -7, ArrowDown: 7 }[event.key]
    if (!step || event.altKey || event.ctrlKey || event.metaKey) return
    event.preventDefault()
    const next = days[days.findIndex((day) => dayKey(day) === focused) + step]
    if (next) grid.current.querySelector(`[data-day="${dayKey(next)}"]`).focus()
  }
  return (
    <>
      <div className="month-names" aria-hidden="true">{days.slice(0, 7).map((day) => <span key={day.getDay()}>{weekday(day)}</span>)}</div>
      <ol className="month" ref={grid} onKeyDown={onKeyDown}>
        {days.map((day) => {
          const key = dayKey(day)
          const isToday = key === dayKey(today)
          const plans = byDay.get(key) ?? []
          return (
            <li key={key} className={`${isToday ? 'is-today' : ''} ${day.getMonth() === date.getMonth() ? '' : 'is-outside'}`}>
              <button type="button" data-day={key} tabIndex={key === focused ? 0 : -1} onFocus={() => setFocused(key)} onClick={() => onOpen(day)}
                aria-current={isToday ? 'date' : undefined} aria-label={[formatDay(day), ...(plans.length ? plans.map(planName) : [t('nothing planned')])].join(', ')}>
                <span className="month-day">{day.getDate()}</span>
                {plans.map((plan) => <span key={`${plan.kind} ${plan.id}`} className="month-plan"><i className={`dot ${plan.kind}`} /><span>{plan.title ?? plan.hallName}</span></span>)}
              </button>
            </li>
          )
        })}
      </ol>
      <ul className="schedule-legend" aria-label={t('Colours')}>{Object.entries(KINDS).map(([kind, name]) => <li key={kind}><i className={`dot ${kind}`} /> {t(name)}</li>)}</ul>
    </>
  )
}

/** True on the first visit after a new booking, until the second value sets it back. Remembered in this browser only. */
function useNewBooking(bookings) {
  const [isNew, setIsNew] = useState(false)
  useEffect(() => {
    const newest = bookings?.filter((booking) => booking.status === 'PAID').sort((a, b) => b.id - a.id)[0]
    if (!newest || newest.id <= Number(localStorage.getItem(NEWEST_SEEN))) return
    localStorage.setItem(NEWEST_SEEN, newest.id)
    toast(t('{{title}} is in your calendar, on {{day}}.', { title: newest.movieTitle, day: formatDay(newest.startsAt) }))
    // oxlint-disable-next-line react/set-state-in-effect -- starts once, when the bookings arrive
    setIsNew(true)
  }, [bookings])
  return [isNew, setIsNew]
}

/** Left and right anywhere on the page, except where they already mean something. */
function useArrowKeys(move) {
  useEffect(() => {
    function onKeyDown(event) {
      const step = { ArrowLeft: -forward(), ArrowRight: forward() }[event.key]
      if (!step || event.defaultPrevented || event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return
      if (event.target.closest?.('input, select, textarea') || document.querySelector('dialog[open]')) return
      event.preventDefault()
      move(step)
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  })
}

function useSwipe(move) {
  const from = useRef(null)
  return {
    onTouchStart: (event) => { from.current = event.touches.length === 1 ? event.touches[0] : null },
    onTouchEnd: (event) => {
      if (!from.current) return
      const x = event.changedTouches[0].clientX - from.current.clientX
      const y = event.changedTouches[0].clientY - from.current.clientY
      from.current = null
      if (Math.abs(x) > 64 && Math.abs(x) > 2 * Math.abs(y)) move(x < 0 ? forward() : -forward())
    },
  }
}
