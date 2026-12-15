import { useEffect, useReducer, useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api.js'
import Status from '../components/Status.jsx'
import Still from '../components/Still.jsx'
import Times from '../components/Times.jsx'
import { formatDay, formatDuration, formatShort, formatTime, groupByDay } from '../format.js'
import { useFetch } from '../hooks.js'

/** Every film with its upcoming showtimes, the one that plays next first. */
function useProgramme() {
  const [state, setState] = useState({})
  const [version, reload] = useReducer((n) => n + 1, 0)
  useEffect(() => {
    let stopped = false
    async function load() {
      const movies = await api('/movies')
      const films = await Promise.all(movies.map(async (movie) => ({ ...movie, showtimes: await api(`/movies/${movie.id}/showtimes`) })))
      const start = (film) => (film.showtimes[0] ? Date.parse(film.showtimes[0].startsAt) : Number.MAX_SAFE_INTEGER)
      return films.sort((a, b) => start(a) - start(b))
    }
    load().then((data) => !stopped && setState({ data }), (error) => !stopped && setState({ error }))
    return () => {
      stopped = true
    }
  }, [version])
  return { ...state, reload }
}

export default function Home() {
  const programme = useProgramme()
  const events = useFetch('/events')
  const next = programme.data?.[0]?.showtimes.length ? programme.data[0] : null

  return (
    <>
      <title>CinemaKo | Films and showtimes</title>
      <h1 className="sr-only">CinemaKo films and showtimes</h1>
      {next && <Opening film={next} />}
      <div className="page">
        <section aria-labelledby="now-showing">
          <h2 id="now-showing">Now showing</h2>
          <Status of={programme} loading="Loading the programme…" />
          {programme.data?.length === 0 && <p>No films are scheduled yet. Check back soon.</p>}
          <ul className="programme">
            {programme.data?.map((film) => <Film key={film.id} film={film} />)}
          </ul>
        </section>
        <section aria-labelledby="upcoming-events">
          <h2 id="upcoming-events">Upcoming events</h2>
          <Status of={events} />
          {events.data?.length === 0 && (
            <p>Nothing planned right now. You can <Link to="/private-hire">hire a hall</Link> for an event of your own.</p>
          )}
          {events.data?.length > 0 && (
            <>
              <ul className="event-lines">
                {events.data.slice(0, 3).map((event) => (
                  <li key={event.id}><strong>{event.title}</strong> <span>{formatShort(event.startsAt)}</span></li>
                ))}
              </ul>
              <p><Link to="/events">See all events</Link></p>
            </>
          )}
        </section>
      </div>
    </>
  )
}

function Opening({ film }) {
  const showtime = film.showtimes[0]
  return (
    <section className="opening" aria-label="Next showing">
      <Still movie={film} />
      <div className="opening-text">
        <h2 className="film-title">{film.title}</h2>
        <p>Plays next, {formatDay(showtime.startsAt)} at {formatTime(showtime.startsAt)} in {showtime.hallName}</p>
        <div className="actions">
          <Link className="button primary" to={`/movies/${film.id}/showtimes/${showtime.id}`}>Choose seats</Link>
          <Link className="button" to={`/movies/${film.id}`}>Watch the trailer</Link>
        </div>
      </div>
    </section>
  )
}

function Film({ film }) {
  const [firstDay] = groupByDay(film.showtimes)
  return (
    <li className="film">
      <Link to={`/movies/${film.id}`} tabIndex={-1} aria-hidden="true"><Still movie={film} /></Link>
      <div>
        <h3 className="film-title"><Link to={`/movies/${film.id}`}>{film.title}</Link></h3>
        <p className="quiet">{film.genre}, {formatDuration(film.durationMinutes)}</p>
        <p>{film.description}</p>
      </div>
      <div className="film-times">
        {firstDay ? (
          <>
            <h4>{firstDay[0]}</h4>
            <Times movieId={film.id} showtimes={firstDay[1]} />
            <Link to={`/movies/${film.id}`}>All days<span className="sr-only"> for {film.title}</span></Link>
          </>
        ) : <p className="quiet">No showings planned yet</p>}
      </div>
    </li>
  )
}
