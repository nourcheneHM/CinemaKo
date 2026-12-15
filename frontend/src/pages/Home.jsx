import { AnimatePresence } from 'motion/react'
import { useState } from 'react'
import { Link } from 'react-router'
import { ButtonLink } from '../components/Button.jsx'
import DateStrip from '../components/DateStrip.jsx'
import FilmCard from '../components/FilmCard.jsx'
import Hero from '../components/Hero.jsx'
import QuickBook from '../components/QuickBook.jsx'
import Rail from '../components/Rail.jsx'
import Status, { PosterSkeletons, Skeleton } from '../components/Status.jsx'
import { formatDate, formatShort, groupByDay } from '../format.js'
import { useFetch, useProgramme } from '../hooks.js'

export default function Home() {
  const programme = useProgramme()
  const events = useFetch('/events')
  const { nowShowing = [], comingSoon = [] } = programme.data ?? {}

  return (
    <>
      <title>CinemaKo | Films and showtimes</title>
      <h1 className="sr-only">CinemaKo films and showtimes</h1>
      {!programme.data && !programme.error && <Skeleton className="skeleton-hero" />}
      {nowShowing.length > 0 && (
        <>
          <Hero films={nowShowing} />
          <QuickBook films={nowShowing} />
        </>
      )}
      <div className="page home">
        <NowShowing programme={programme} films={nowShowing} />
        {comingSoon.length > 0 && (
          <section aria-labelledby="coming-soon">
            <div className="section-head"><h2 id="coming-soon">Coming soon</h2></div>
            <Rail label="Coming soon">
              {comingSoon.map((film) => (
                <FilmCard key={film.id} film={film} note={film.releaseDate ? `From ${formatDate(film.releaseDate)}` : 'Dates to be announced'} />
              ))}
            </Rail>
          </section>
        )}
        <section className="home-events" aria-labelledby="upcoming-events">
          <div>
            <h2 id="upcoming-events">Events</h2>
            <p className="quiet">Special nights, talks and marathons.</p>
          </div>
          <div>
            <Status of={events} />
            {events.data?.length === 0 && <p>Nothing planned right now.</p>}
            <ul className="event-lines">
              {events.data?.slice(0, 3).map((event) => (
                <li key={event.id}><strong>{event.title}</strong> <span className="quiet">{formatShort(event.startsAt)}</span></li>
              ))}
            </ul>
            {events.data?.length > 0 && <ButtonLink to="/events">See all events</ButtonLink>}
          </div>
        </section>
        <section className="hire-band" aria-labelledby="hire">
          <h2 id="hire" className="display">Take the whole hall</h2>
          <p>Birthdays, premieres and talks, on the big screen with your own guest list.</p>
          <ButtonLink to="/private-hire">Hire a hall</ButtonLink>
        </section>
      </div>
    </>
  )
}

function NowShowing({ programme, films }) {
  const days = groupByDay(films.flatMap((film) => film.showtimes).sort((a, b) => a.startsAt.localeCompare(b.startsAt)))
  const [chosenDay, setDay] = useState(null)
  const [day, dayShowtimes] = days.find(([name]) => name === chosenDay) ?? days[0] ?? []

  return (
    <section aria-labelledby="now-showing">
      <div className="section-head">
        <h2 id="now-showing">Now showing</h2>
        {day && <DateStrip days={days} value={day} onChange={setDay} />}
      </div>
      <Status of={programme} loading="Loading the programme…"><PosterSkeletons /></Status>
      {programme.data && films.length === 0 && <p>No films are scheduled right now. <Link to="/events">See the events</Link></p>}
      {day && (
        <Rail label="Now showing">
          <AnimatePresence mode="popLayout" initial={false}>
            {films.map((film) => ({ film, showtimes: dayShowtimes.filter((s) => s.movieId === film.id) }))
              .filter(({ showtimes }) => showtimes.length)
              .map(({ film, showtimes }) => <FilmCard key={film.id} film={film} showtimes={showtimes} />)}
          </AnimatePresence>
        </Rail>
      )}
    </section>
  )
}
