import { t } from 'i18next'
import { useState } from 'react'
import DataTable from '../../components/DataTable.jsx'
import Status, { Empty, Skeleton } from '../../components/Status.jsx'
import { formatShort, percent, price } from '../../format.js'
import { useFetch } from '../../hooks.js'
import { mark } from '../../i18n.js'
import { curve, SEAT_SPACING, seatLabel, TYPE_NAMES } from '../../seats.js'

const PERIODS = { ALL: mark('All showings'), UPCOMING: mark('Upcoming'), LAST_7_DAYS: mark('Last 7 days'), LAST_30_DAYS: mark('Last 30 days') }
const showingCount = (count) => t('{{count}} showings', { count })
const soldIn = (seats, showings) => t('{{seats}} in {{showings}}', { seats: t('{{count}} seats', { count: seats }), showings: showingCount(showings) })

export default function Analytics() {
  const [period, setPeriod] = useState('ALL')
  const analytics = useFetch(`/admin/analytics?period=${period}`)
  // The old numbers stay, dimmed, while another period loads
  const [shown, setShown] = useState(null)
  if (analytics.data && analytics.data !== shown) setShown(analytics.data)

  return (
    <>
      <div className="section-head">
        <h1>{t('Analytics')}</h1>
        <select className="period" aria-label={t('Showings to include')} value={period} onChange={(event) => setPeriod(event.target.value)}>
          {Object.entries(PERIODS).map(([key, name]) => <option key={key} value={key}>{t(name)}</option>)}
        </select>
      </div>
      <p className="quiet">{t('Paid bookings only, for showings that start in this period.')}</p>
      {(!shown || analytics.error) && <Status of={analytics}><Skeleton className="skeleton-row" lines={5} /></Status>}
      {shown && (
        <div className={`analytics ${analytics.data ? '' : 'is-old'}`} aria-busy={!analytics.data && !analytics.error}>
          {shown.showings.length === 0 ? <Empty icon="clock" title={t('No showings in this period')}>{t('Choose another period above.')}</Empty> : (
            <>
              <Films films={shown.films} />
              <Hours hours={shown.hours} />
              <section aria-labelledby="seats-sold">
                <h2 id="seats-sold">{t('Where people sit')}</h2>
                <div className="heat-halls">{shown.halls.filter((hall) => hall.showings).map((hall) => <HeatMap key={hall.name} hall={hall} />)}</div>
              </section>
              <section aria-labelledby="occupancy-per-showing">
                <h2 id="occupancy-per-showing">{t('Occupancy per showtime')}</h2>
                <Occupancy showings={shown.showings} />
              </section>
            </>
          )}
        </div>
      )}
    </>
  )
}

/** This chart and the next carry every value as text, so they need no separate table. */
function Films({ films }) {
  const most = Math.max(...films.map((film) => film.revenue))
  return (
    <section aria-labelledby="film-revenue">
      <h2 id="film-revenue">{t('Revenue per film')}</h2>
      <p className="quiet">{t('Seats and the snacks sold with them.')}</p>
      <ul className="bars">
        {films.map((film) => {
          const details = soldIn(film.soldSeats, film.showings)
          return (
            <li key={film.movieId} tabIndex={0} data-tip={details}>
              <span>{film.title}</span>
              <div style={{ '--share': most ? film.revenue / most : 0 }}><span className="bar" /><span>{price(film.revenue)}</span></div>
              <span className="sr-only">{details}</span>
            </li>
          )
        })}
      </ul>
    </section>
  )
}

function Hours({ hours }) {
  const most = Math.max(...hours.map((hour) => hour.soldSeats))
  return (
    <section aria-labelledby="busiest-hours">
      <h2 id="busiest-hours">{t('Busiest hours')}</h2>
      <p className="quiet">{t('Seats sold, by the hour the film starts.')}</p>
      <ul className="columns">
        {hours.map(({ hour, soldSeats, showings }) => {
          const details = showings ? soldIn(soldSeats, showings) : t('No showings')
          return (
            <li key={hour} tabIndex={0} data-tip={details} style={{ '--share': most ? soldSeats / most : 0 }}>
              <span className="sr-only">{hour}:00, {details}</span>
              <span aria-hidden="true">{showings > 0 && soldSeats}</span>
              <span className="bar" />
              <span className="hour" aria-hidden="true">{String(hour).padStart(2, '0')}</span>
            </li>
          )
        })}
      </ul>
    </section>
  )
}

const ROW_PITCH = 1.2 // in seat widths

function HeatMap({ hall }) {
  const { seats } = hall
  const most = Math.max(...seats.map((seat) => seat.sold))
  const xs = seats.map((seat) => seat.x)
  const left = Math.min(...xs)
  const right = Math.max(...xs)
  const rows = [...new Set(seats.map((seat) => seat.rowLabel))]
  // In seat widths, with the same bend as the seat picker
  const bend = (x) => (curve(right) - curve(x)) / SEAT_SPACING
  const place = (x, row) => ({ '--x': (x - left) / SEAT_SPACING + 1, '--y': rows.indexOf(row) * ROW_PITCH + bend(x) })
  const size = { '--across': (right - left) / SEAT_SPACING + 2, '--down': (rows.length - 1) * ROW_PITCH + bend(0) + 1 }

  return (
    <figure className="heat">
      <figcaption><h3>{hall.name}</h3><p className="quiet">{showingCount(hall.showings)}</p></figcaption>
      <div className="heat-screen">{t('Screen')}</div>
      <div className="heat-map" role="img" aria-label={t('Seats of {{hall}}, stronger in colour the more often they were sold. The table below has the numbers.', { hall: hall.name })} style={size}>
        {rows.map((row) => <span key={row} className="heat-row" style={{ ...place(left, row), '--x': 0 }}>{row}</span>)}
        {seats.map((seat) => (
          <span key={seat.seatId} className={`heat-seat ${seat.sold ? '' : 'is-empty'}`} data-tip={`${seatLabel(seat)}: ${t('sold {{count}} times', { count: seat.sold })}`}
            style={{ ...place(seat.x, seat.rowLabel), '--share': most > 1 ? (seat.sold - 1) / (most - 1) : 1 }} />
        ))}
      </div>
      <div className="heat-scale" aria-hidden="true">
        <span className="heat-seat is-empty" /> {t('Never sold')}
        {most > 0 && <><span className="heat-ramp" /> {most > 1 ? t('1 to {{count}} times', { count: most }) : t('Once')}</>}
      </div>
      <details>
        <summary>{t('Show as a table')}</summary>
        <DataTable name={t('Seats of {{hall}}', { hall: hall.name })} list={{ data: seats.map((seat) => ({ ...seat, id: seat.seatId })) }} startSort={{ index: 2, down: true }}
          columns={[
            { label: t('Seat'), value: seatLabel },
            { label: t('Type'), value: (seat) => t(TYPE_NAMES[seat.type]) },
            { label: t('Times sold'), value: (seat) => seat.sold },
          ]} />
      </details>
    </figure>
  )
}

function Occupancy({ showings }) {
  return (
    <DataTable name={t('Showtimes')} list={{ data: showings.map((showing) => ({ ...showing, id: showing.showtimeId })) }} startSort={{ index: 3, down: true }}
      columns={[
        { label: t('Starts'), value: (s) => s.startsAt, text: (s) => formatShort(s.startsAt) },
        { label: t('Film'), value: (s) => s.movieTitle },
        { label: t('Hall'), value: (s) => s.hallName },
        {
          label: t('Filled'), value: (s) => percent(s.soldSeats, s.capacity), text: (s) => `${percent(s.soldSeats, s.capacity)}%`,
          show: (s) => (
            <div className="filled">
              <progress max={s.capacity} value={s.soldSeats} aria-hidden="true" />
              <span><strong>{percent(s.soldSeats, s.capacity)}%</strong> <span className="quiet">{t('{{number}} of {{total}}', { number: s.soldSeats, total: s.capacity })}</span></span>
            </div>
          ),
        },
      ]} />
  )
}
