import { t } from 'i18next'
import { formatDay, formatTime } from '../format.js'
import { useFile } from '../hooks.js'
import { snackNames } from '../snacks.js'
import Icon from './Icon.jsx'
import Status from './Status.jsx'

/** A saved ticket (offline.js) brings its code as booking.qr, and loads nothing. */
export default function Ticket({ booking }) {
  const image = useFile(booking.qr ? null : `/bookings/${booking.id}/ticket`)
  const calendar = useFile(booking.qr ? null : `/bookings/${booking.id}/calendar`)
  const code = booking.qr ?? image.url

  const seats = booking.seats.map((seat) => seat.label).join(', ')
  return (
    <section className="ticket" aria-label={t('Ticket for {{title}}', { title: booking.movieTitle })}>
      <div className="ticket-text">
        <h2 className="display">{booking.movieTitle}</h2>
        <dl>
          <div><dt>{t('Day')}</dt><dd>{formatDay(booking.startsAt)}</dd></div>
          <div><dt>{t('Time')}</dt><dd>{formatTime(booking.startsAt)}</dd></div>
          <div><dt>{t('Hall')}</dt><dd>{booking.hallName}</dd></div>
          <div><dt>{booking.seats.length === 1 ? t('Seat') : t('Seats')}</dt><dd>{seats}</dd></div>
          {booking.snacks.length > 0 && <div><dt>{t('Snacks')}</dt><dd>{snackNames(booking.snacks)}</dd></div>}
        </dl>
        <p>{t('One code for everyone on this booking. Arrive together and show it once at the door.')}</p>
        {booking.pickupCode && (
          <p className="pickup">
            {booking.snacksCollectedAt ? t('Your snacks are picked up.') : <>{t('Snack pickup code')} <strong>{booking.pickupCode}</strong></>}
          </p>
        )}
        {calendar.url && <a className="button" href={calendar.url} download={`cinemako-${booking.id}.ics`}><Icon name="calendar" /> {t('Add to calendar')}</a>}
        {!booking.qr && <Status of={calendar} loading={t('Preparing the calendar file…')}>{null}</Status>}
      </div>
      <div className="ticket-code">
        {!code && <Status of={image} loading={t('Loading your code…')} />}
        {code && <img src={code} width="240" height="240" alt={t('Ticket QR code')} />}
        {code && <a href={code} download={`cinemako-ticket-${booking.id}.png`}>{t('Save the code')}</a>}
      </div>
    </section>
  )
}
