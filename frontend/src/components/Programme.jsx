import { AnimatePresence } from 'motion/react'
import { useState } from 'react'
import { formatDate, formatDay, formatTime, groupByDay } from '../format.js'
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
        <h2 id="now-showing">Now showing</h2>
        {day && <DateStrip days={days} value={day} onChange={setDay} />}
      </div>
      <Status of={programme} loading="Loading the programme…"><PosterSkeletons /></Status>
      {programme.data && films.length === 0 && (
        <Empty icon="film" title="No films are scheduled right now" action={<ButtonLink to="/events">See the events</ButtonLink>}>
          New showtimes appear here as soon as they are planned.
        </Empty>
      )}
      {day && (
        <List label="Now showing">
          <AnimatePresence mode="popLayout" initial={false}>
            {films.map((film) => ({ film, showtimes: dayShowtimes.filter((s) => s.movieId === film.id) }))
              .filter(({ showtimes }) => showtimes.length)
              .map(({ film, showtimes }) => <FilmCard key={film.id} film={film} showtimes={showtimes} />)}
          </AnimatePresence>
        </List>
      )}
      {privately.data?.filter((hire) => formatDay(hire.startsAt) === day).map((hire) => (
        <p key={hire.hallName + hire.startsAt} className="quiet hall-closed">{hire.hallName}: private screening from {formatTime(hire.startsAt)} to {formatTime(hire.endsAt)}</p>
      ))}
      {children}
    </section>
  )
}

export function ComingSoon({ films }) {
  return (
    <section aria-labelledby="coming-soon">
      <div className="section-head"><h2 id="coming-soon">Coming soon</h2></div>
      <FilmGrid label="Coming soon">{films.map((film) => <FilmCard key={film.id} film={film} note={comingNote(film)} />)}</FilmGrid>
    </section>
  )
}

export const FilmGrid = ({ label, children }) => <ul className="film-grid" aria-label={label}>{children}</ul>

// oxlint-disable-next-line react/only-export-components -- one small helper, not worth a file
export const comingNote = (film) => (film.releaseDate ? `From ${formatDate(film.releaseDate)}` : 'Dates to be announced')
