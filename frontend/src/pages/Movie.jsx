import { Link, useParams } from 'react-router'
import Status from '../components/Status.jsx'
import Still from '../components/Still.jsx'
import Times from '../components/Times.jsx'
import { formatDuration, groupByDay, youtubeId } from '../format.js'
import { useFetch } from '../hooks.js'

export default function Movie() {
  const { movieId } = useParams()
  const movie = useFetch(`/movies/${movieId}`)
  const showtimes = useFetch(`/movies/${movieId}/showtimes`)
  if (!movie.data) return <div className="page"><Status of={movie} /></div>

  const film = movie.data
  const trailer = youtubeId(film.trailerUrl)
  return (
    <div className="page">
      <title>{`${film.title} | CinemaKo`}</title>
      <div className="movie-head">
        <h1 className="film-title">{film.title}</h1>
        <p className="quiet">{film.genre}, {formatDuration(film.durationMinutes)}</p>
        <p>{film.description}</p>
      </div>
      <div className="trailer">
        {trailer ? (
          <iframe src={`https://www.youtube-nocookie.com/embed/${trailer}`} title={`Trailer for ${film.title}`}
            allow="encrypted-media; picture-in-picture; fullscreen" />
        ) : <Still movie={film} />}
        {!trailer && film.trailerUrl && <a href={film.trailerUrl} target="_blank" rel="noreferrer">Watch the trailer (opens a new tab)</a>}
      </div>
      <section aria-labelledby="showtimes">
        <h2 id="showtimes">Showtimes</h2>
        <p className="quiet">Prices are for a standard seat.</p>
        <Status of={showtimes} />
        {showtimes.data?.length === 0 && <p>No showings planned yet. <Link to="/">See what else is on</Link></p>}
        <div className="days">
          {groupByDay(showtimes.data ?? []).map(([day, list]) => (
            <section key={day} aria-label={day}>
              <h3>{day}</h3>
              <Times movieId={movieId} showtimes={list} withPrice />
            </section>
          ))}
        </div>
      </section>
    </div>
  )
}
