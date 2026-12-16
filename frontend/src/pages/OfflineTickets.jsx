import { t } from 'i18next'
import { Brand } from '../components/Header.jsx'
import { Empty } from '../components/Status.jsx'
import Ticket from '../components/Ticket.jsx'
import { savedTickets } from '../offline.js'

/** Instead of every page that needs a login, while there is no connection. */
export default function OfflineTickets() {
  const tickets = savedTickets()
  return (
    <main id="main" tabIndex={-1} className="page">
      <title>{`${t('Saved tickets')} | CinemaKo`}</title>
      <Brand />
      <h1>{t('Saved tickets')}</h1>
      {tickets.map((booking) => <Ticket key={booking.id} booking={booking} />)}
      {tickets.length === 0 && (
        <Empty icon="ticket" title={t('No saved tickets on this device')}>{t('On a phone, your tickets are saved when you open them once with a connection.')}</Empty>
      )}
    </main>
  )
}
