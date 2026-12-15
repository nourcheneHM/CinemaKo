import { motion } from 'motion/react'
import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { Backdrop, Poster } from '../components/Artwork.jsx'
import { Button } from '../components/Button.jsx'
import DateStrip from '../components/DateStrip.jsx'
import Status, { Skeleton } from '../components/Status.jsx'
import { TrailerButton } from '../components/Trailer.jsx'
import { formatDate, formatDuration, formatTime, groupByDay, price } from '../format.js'
import { useFetch } from '../hooks.js'

export default function Movie() {
  const { movieId } = useParams()
  const movie = useFetch(`/movies/${movieId}`)
  const showtimes = useFetch(`/movies/${movieId}/showtimes`)
  const [chosenDay, setDay] = useState(null)
  if (!movie.data) {
    return movie.error ? <div className="page"><Status of={movie} /></div> : <Skeleton className="skeleton-hero" />
  }

  const film = movie.data
  const days = groupByDay(showtimes.data ?? [])
  const [day, dayShowtimes = []] = days.find(([name]) => name === chosenDay) ?? days[0] ?? []
  const halls = [...Map.groupBy(dayShowtimes, (s) => s.hallName)]

  return (
    <>
      <title>{`${film.title} | CinemaKo`}</title>
      <section className="film-hero">
        <Backdrop movie={film} className="is-blurred" />
        <div className="film-hero-content">
          <Poster movie={film} />
          <div className="film-hero-text">
            <h1 className="display">{film.title}</h1>
            <p className="hero-meta">{film.genre}, {formatDuration(film.durationMinutes)}</p>
            <p>{film.description}</p>
            <div className="actions">
              {days.length > 0 && (
                <Button className="primary" onClick={() => document.getElementById('showtimes').scrollIntoView()}>See showtimes</Button>
              )}
              <TrailerButton movie={film} />
            </div>
          </div>
        </div>
      </section>
      <div className="page">
        <section aria-labelledby="showtimes">
          <div className="section-head">
            <h2 id="showtimes">Showtimes</h2>
            {day && <DateStrip days={days} value={day} onChange={setDay} />}
          </div>
          <Status of={showtimes}><Skeleton lines={2} className="skeleton-row" /></Status>
          {showtimes.data?.length === 0 && (
            <p>
              {film.releaseDate ? `In our halls from ${formatDate(film.releaseDate)}. Booking opens soon.` : 'No showings planned yet.'}
              {' '}<Link to="/">See what’s on now</Link>
            </p>
          )}
          {halls.map(([hall, list]) => (
            <section key={hall} className="hall-times" aria-label={`${hall}, ${day}`}>
              <h3>{hall}</h3>
              <ul className="times large">
                {list.map((showtime) => (
                  <li key={showtime.id}>
                    <motion.div whileHover={{ y: -3 }} whileTap={{ scale: 0.96 }}>
                      <Link to={`/movies/${movieId}/showtimes/${showtime.id}`}>
                        <strong className="display">{formatTime(showtime.startsAt)}</strong>
                        <span>{price(showtime.basePrice)} standard</span>
                      </Link>
                    </motion.div>
                  </li>
                ))}
              </ul>
            </section>
          ))}
        </section>
      </div>
    </>
  )
}
