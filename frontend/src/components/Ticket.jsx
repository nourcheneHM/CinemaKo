import { t } from 'i18next'
import { formatDay, formatTime } from '../format.js'
import { useFile } from '../hooks.js'
import { snackNames } from '../snacks.js'
import Icon from './Icon.jsx'
import Status from './Status.jsx'

export default function Ticket({ booking }) {
  const image = useFile(`/bookings/${booking.id}/ticket`)
  const calendar = useFile(`/bookings/${booking.id}/calendar`)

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
        <Status of={calendar} loading={t('Preparing the calendar file…')}>{null}</Status>
      </div>
      <div className="ticket-code">
        <Status of={image} loading={t('Loading your code…')} />
        {image.url && <img src={image.url} width="240" height="240" alt={t('Ticket QR code')} />}
        {image.url && <a href={image.url} download={`cinemako-ticket-${booking.id}.png`}>{t('Save the code')}</a>}
      </div>
    </section>
  )
}
