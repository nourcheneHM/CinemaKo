import { t } from 'i18next'
import { AnimatePresence } from 'motion/react'
import { useState } from 'react'
import { dayKey } from '../diary.js'
import { formatDate, formatTime, groupByDay } from '../format.js'
import { useFetch } from '../hooks.js'
import { ButtonLink } from './Button.jsx'
import DateStrip from './DateStrip.jsx'
import FilmCard from './FilmCard.jsx'
import Rail from './Rail.jsx'
import Status, { Empty, PosterSkeletons } from './Status.jsx'

/** Films of one day with their times. List is how the cards are laid out: Rail, or FilmGrid to show all of them. */
export function NowShowing({ programme, List = Rail, children }) {
  const films = programme.data?.nowShowing ?? []
  const days = groupByDay(films.flatMap((film) => film.showtimes).sort((a, b) => a.startsAt.localeCompare(b.startsAt)))
  const [chosenDay, setDay] = useState(null)
  const privately = useFetch('/showtimes/private')
  const [day, dayShowtimes] = days.find(([name]) => name === chosenDay) ?? days[0] ?? []

  return (
    <section aria-labelledby="now-showing">
      <div className="section-head">
        <h2 id="now-showing">{t('Now showing')}</h2>
        {day && <DateStrip days={days} value={day} onChange={setDay} />}
      </div>
      <Status of={programme} loading={t('Loading the programme…')}><PosterSkeletons /></Status>
      {programme.data && films.length === 0 && (
        <Empty icon="film" title={t('No films are scheduled right now')} action={<ButtonLink to="/events">{t('See the events')}</ButtonLink>}>
          {t('New showtimes appear here as soon as they are planned.')}
        </Empty>
      )}
      {day && (
        <List label={t('Now showing')}>
          <AnimatePresence mode="popLayout" initial={false}>
            {films.map((film) => ({ film, showtimes: dayShowtimes.filter((s) => s.movieId === film.id) }))
              .filter(({ showtimes }) => showtimes.length)
              .map(({ film, showtimes }) => <FilmCard key={film.id} film={film} showtimes={showtimes} />)}
          </AnimatePresence>
        </List>
      )}
      {privately.data?.filter((hire) => dayKey(new Date(hire.startsAt)) === day).map((hire) => (
        <p key={hire.hallName + hire.startsAt} className="quiet hall-closed">{t('{{hall}}: private screening from {{from}} to {{to}}', { hall: hire.hallName, from: formatTime(hire.startsAt), to: formatTime(hire.endsAt) })}</p>
      ))}
      {children}
    </section>
  )
}

export function ComingSoon({ films }) {
  return (
    <section aria-labelledby="coming-soon">
      <div className="section-head"><h2 id="coming-soon">{t('Coming soon')}</h2></div>
      <FilmGrid label={t('Coming soon')}>{films.map((film) => <FilmCard key={film.id} film={film} note={comingNote(film)} />)}</FilmGrid>
    </section>
  )
}

export const FilmGrid = ({ label, children }) => <ul className="film-grid" aria-label={label}>{children}</ul>

// oxlint-disable-next-line react/only-export-components -- one small helper, not worth a file
export const comingNote = (film) => (film.releaseDate ? t('From {{date}}', { date: formatDate(film.releaseDate) }) : t('Dates to be announced'))
