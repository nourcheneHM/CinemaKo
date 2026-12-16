import { t } from 'i18next'
import { motion } from 'motion/react'
import { useState, ViewTransition } from 'react'
import { Link, Navigate, useLocation, useParams } from 'react-router'
import { Backdrop, Poster } from '../components/Artwork.jsx'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import { Button, ButtonLink } from '../components/Button.jsx'
import DateStrip from '../components/DateStrip.jsx'
import HeartButton from '../components/HeartButton.jsx'
import Reviews from '../components/Reviews.jsx'
import Status, { Empty, Skeleton } from '../components/Status.jsx'
import { TrailerButton } from '../components/Trailer.jsx'
import { dayKey } from '../diary.js'
import { formatDate, formatDay, formatDuration, formatTime, groupByDay, price } from '../format.js'
import { useFetch } from '../hooks.js'
import { comma, mark, stored } from '../i18n.js'
import { NotFound } from './Errors.jsx'

export default function Movie() {
  const { movieId } = useParams()
  const known = useLocation().state?.film // from the card that was clicked, so its poster has somewhere to go
  const movie = useFetch(`/movies/${movieId}`)
  const showtimes = useFetch(`/movies/${movieId}/showtimes`)
  const privately = useFetch('/showtimes/private')
  const reviews = useFetch(`/movies/${movieId}/reviews`)
  const [chosenDay, setDay] = useState(null)
  if ([400, 404].includes(movie.error?.status)) return <NotFound title={t('We can’t find this film')} />
  const film = movie.data ?? known
  if (!film) {
    return movie.error ? <div className="page"><Status of={movie} /></div> : <Skeleton className="skeleton-hero" />
  }

  if (film.eventId) return <Navigate to="/events" replace />
  const days = groupByDay(showtimes.data ?? [])
  const [day, dayShowtimes = []] = days.find(([name]) => name === chosenDay) ?? days[0] ?? []
  const closed = (privately.data ?? []).filter((hire) => dayKey(new Date(hire.startsAt)) === day).map((hire) => ({ ...hire, isPrivate: true }))
  const halls = [...Map.groupBy([...dayShowtimes, ...closed].sort((a, b) => a.startsAt.localeCompare(b.startsAt)), (s) => s.hallName)]

  return (
    <>
      <title>{`${film.title} | CinemaKo`}</title>
      <section className="film-hero">
        <Backdrop movie={film} className="is-blurred" />
        <div className="film-hero-content">
          <Breadcrumbs trail={[[mark('Movies'), '/movies']]} page={film.title} />
          <ViewTransition name={`film-${film.id}`} share="film" default="none"><Poster movie={film} /></ViewTransition>
          <div className="film-hero-text">
            <h1 className="display">{film.title}</h1>
            <p className="hero-meta">{stored(film.genre)}{comma()}{formatDuration(film.durationMinutes)}</p>
            {reviews.data?.count > 0 && (
              <p><a href="#reviews"><span className="gold" aria-hidden="true">★</span> {t('{{value}} out of 5', { value: reviews.data.average.toFixed(1) })}{comma()}{t('{{count}} reviews', { count: reviews.data.count })}</a></p>
            )}
            <p>{stored(film.description)}</p>
            <div className="actions">
              {days.length > 0 && (
                <Button className="primary" onClick={() => document.getElementById('showtimes').scrollIntoView()}>{t('See showtimes')}</Button>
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
            <h2 id="showtimes">{t('Showtimes')}</h2>
            {day && <DateStrip days={days} value={day} onChange={setDay} />}
          </div>
          <Status of={showtimes}><Skeleton lines={2} className="skeleton-row" /></Status>
          {showtimes.data?.length === 0 && (
            <Empty icon="clock" title={film.releaseDate ? t('In our halls from {{date}}', { date: formatDate(film.releaseDate) }) : t('No showings planned yet')}
              action={<ButtonLink to="/movies">{t('See what’s on now')}</ButtonLink>}>
              {t('Booking opens as soon as the showtimes are set.')}
            </Empty>
          )}
          {halls.map(([hall, list]) => (
            <section key={hall} className="hall-times" aria-label={`${hall}, ${formatDay(list[0].startsAt)}`}>
              <h3>{hall}</h3>
              <ul className="times large">
                {list.map((showtime) => (showtime.isPrivate ? (
                  <li key={`private ${showtime.startsAt}`} className="private-screening">
                    <strong>{t('Private screening')}</strong>
                    <span>{t('{{from}} to {{to}}', { from: formatTime(showtime.startsAt), to: formatTime(showtime.endsAt) })}</span>
                  </li>
                ) : (
                  <li key={showtime.id}>
                    <motion.div whileHover={{ y: -3 }} whileTap={{ scale: 0.96 }}>
                      <Link to={`/movies/${movieId}/showtimes/${showtime.id}`}>
                        <strong className="display">{formatTime(showtime.startsAt)}</strong>
                        <span>{t('{{price}} standard', { price: price(showtime.basePrice) })}</span>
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
