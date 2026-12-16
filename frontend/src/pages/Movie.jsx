import { motion } from 'motion/react'
import { useState } from 'react'
import { Link, Navigate, useParams } from 'react-router'
import { Backdrop, Poster } from '../components/Artwork.jsx'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import { Button, ButtonLink } from '../components/Button.jsx'
import DateStrip from '../components/DateStrip.jsx'
import HeartButton from '../components/HeartButton.jsx'
import Reviews from '../components/Reviews.jsx'
import Status, { Empty, Skeleton } from '../components/Status.jsx'
import { TrailerButton } from '../components/Trailer.jsx'
import { formatDate, formatDay, formatDuration, formatTime, groupByDay, price } from '../format.js'
import { useFetch } from '../hooks.js'
import { NotFound } from './Errors.jsx'

export default function Movie() {
  const { movieId } = useParams()
  const movie = useFetch(`/movies/${movieId}`)
  const showtimes = useFetch(`/movies/${movieId}/showtimes`)
  const privately = useFetch('/showtimes/private')
  const reviews = useFetch(`/movies/${movieId}/reviews`)
  const [chosenDay, setDay] = useState(null)
  if ([400, 404].includes(movie.error?.status)) return <NotFound what="film" />
  if (!movie.data) {
    return movie.error ? <div className="page"><Status of={movie} /></div> : <Skeleton className="skeleton-hero" />
  }

  const film = movie.data
  if (film.eventId) return <Navigate to="/events" replace />
  const days = groupByDay(showtimes.data ?? [])
  const [day, dayShowtimes = []] = days.find(([name]) => name === chosenDay) ?? days[0] ?? []
  const closed = (privately.data ?? []).filter((hire) => formatDay(hire.startsAt) === day).map((hire) => ({ ...hire, isPrivate: true }))
  const halls = [...Map.groupBy([...dayShowtimes, ...closed].sort((a, b) => a.startsAt.localeCompare(b.startsAt)), (s) => s.hallName)]

  return (
    <>
      <title>{`${film.title} | CinemaKo`}</title>
      <section className="film-hero">
        <Backdrop movie={film} className="is-blurred" />
        <div className="film-hero-content">
          <Breadcrumbs trail={[['Home', '/'], ['Movies', '/movies']]} page={film.title} />
          <Poster movie={film} />
          <div className="film-hero-text">
            <h1 className="display">{film.title}</h1>
            <p className="hero-meta">{film.genre}, {formatDuration(film.durationMinutes)}</p>
            {reviews.data?.count > 0 && (
              <p><a href="#reviews"><span className="gold" aria-hidden="true">★</span> {reviews.data.average.toFixed(1)} out of 5, {reviews.data.count === 1 ? '1 review' : `${reviews.data.count} reviews`}</a></p>
            )}
            <p>{film.description}</p>
            <div className="actions">
              {days.length > 0 && (
                <Button className="primary" onClick={() => document.getElementById('showtimes').scrollIntoView()}>See showtimes</Button>
              )}
              <TrailerButton movie={film} />
              <HeartButton film={film} withText />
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
            <Empty icon="clock" title={film.releaseDate ? `In our halls from ${formatDate(film.releaseDate)}` : 'No showings planned yet'}
              action={<ButtonLink to="/movies">See what’s on now</ButtonLink>}>
              Booking opens as soon as the showtimes are set.
            </Empty>
          )}
          {halls.map(([hall, list]) => (
            <section key={hall} className="hall-times" aria-label={`${hall}, ${day}`}>
              <h3>{hall}</h3>
              <ul className="times large">
                {list.map((showtime) => (showtime.isPrivate ? (
                  <li key={`private ${showtime.startsAt}`} className="private-screening">
                    <strong>Private screening</strong>
                    <span>{formatTime(showtime.startsAt)} to {formatTime(showtime.endsAt)}</span>
                  </li>
                ) : (
                  <li key={showtime.id}>
                    <motion.div whileHover={{ y: -3 }} whileTap={{ scale: 0.96 }}>
                      <Link to={`/movies/${movieId}/showtimes/${showtime.id}`}>
                        <strong className="display">{formatTime(showtime.startsAt)}</strong>
                        <span>{price(showtime.basePrice)} standard</span>
                      </Link>
                    </motion.div>
                  </li>
                )))}
              </ul>
            </section>
          ))}
        </section>
        <Reviews movieId={movieId} reviews={reviews} />
      </div>
    </>
  )
}
