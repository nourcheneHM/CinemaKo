import { useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api.js'
import { recap } from '../diary.js'
import { formatDate, formatDuration } from '../format.js'
import { useAction, useFetch } from '../hooks.js'
import { toast } from '../toast.js'
import { Poster } from './Artwork.jsx'
import { Button, ButtonLink } from './Button.jsx'
import StarInput from './StarInput.jsx'
import Status, { Empty, PosterSkeletons } from './Status.jsx'

/** Films they saw with us, their own stars, and what the year looked like. */
export default function Diary() {
  const diary = useFetch('/me/diary')
  const seen = diary.data ?? []
  const years = [...new Set(seen.map((show) => new Date(show.startsAt).getFullYear()))]
  const [chosen, setChosen] = useState(null)
  const year = chosen ?? years[0]
  const summary = recap(seen, year)
  const rate = useAction(async (show, stars) => {
    await api(`/me/diary/${show.movieId}/rating`, { method: 'PUT', body: { stars } })
    diary.reload()
  })
  return (
    <>
      <Status of={diary} loading="Loading your diary…"><PosterSkeletons /></Status>
      {diary.data?.length === 0 && (
        <Empty icon="film" title="No films yet" action={<ButtonLink className="primary" to="/movies">See what’s showing</ButtonLink>}>
          Every film you see with us is kept here, with your own stars.
        </Empty>
      )}
      {summary && (
        <>
          <section aria-labelledby="recap">
            <div className="section-head">
              <h2 id="recap">Your {year} at the cinema</h2>
              {years.length > 1 && (
                <label className="recap-year">Year
                  <select value={year} onChange={(event) => setChosen(Number(event.target.value))}>{years.map((y) => <option key={y}>{y}</option>)}</select>
                </label>
              )}
            </div>
            <Recap {...summary} />
          </section>
          <section aria-labelledby="seen">
            <div className="section-head"><h2 id="seen">Films you’ve seen</h2><p className="quiet">Only you can see these stars.</p></div>
            {rate.error && <p className="notice error" role="alert">{rate.error}</p>}
            <ul className="film-grid diary-films">
              {summary.shows.map((show) => (
                <li key={show.showtimeId}>
                  <Link to={`/movies/${show.movieId}`}><Poster movie={show} /><strong>{show.title}</strong></Link>
                  <p className="quiet">{formatDate(show.startsAt)}, {show.hallName}</p>
                  <StarInput legend={`Your stars for ${show.title}, ${formatDate(show.startsAt)}`} name={`stars-${show.showtimeId}`} value={show.stars} onChange={(stars) => rate.run(show, stars)} />
                </li>
              ))}
            </ul>
          </section>
        </>
      )}
      <Watchlist />
    </>
  )
}

/** The year in marquee lettering. Gold is what is theirs. */
function Recap({ films, shows, minutes, genre, hall, best }) {
  return (
    <p className="recap display">
      <b>{films === 1 ? '1 film' : `${films} films`}</b>{shows.length > films && <> in <b>{shows.length} visits</b></>} and <b>{formatDuration(minutes)}</b> in the dark.
      {' '}Mostly <b>{genre.toLowerCase()}</b>, mostly in <b>{hall}</b>.
      {best && <> Nothing beat <b>{best.title}</b>.</>}
    </p>
  )
}

function Watchlist() {
  const movies = useFetch('/movies')
  const watchlist = useFetch('/me/watchlist')
  const films = movies.data && watchlist.data ? movies.data.filter((film) => watchlist.data.includes(film.id)) : undefined
  const remove = useAction(async (film) => {
    await api(`/me/watchlist/${film.id}`, { method: 'DELETE' })
    toast(`${film.title} is off your watchlist.`)
    watchlist.reload()
  })
  return (
    <section aria-labelledby="watchlist">
      <div className="section-head"><h2 id="watchlist">Films you want to see</h2></div>
      <Status of={{ data: films, error: movies.error ?? watchlist.error, reload: () => { movies.reload(); watchlist.reload() } }} loading="Loading your watchlist…" />
      {films?.length === 0 && <p className="quiet">Nothing here yet. Choose “Want to see it” on a film’s page. It then also appears in your calendar on the day it comes out.</p>}
      {remove.error && <p className="notice error" role="alert">{remove.error}</p>}
      {films?.length > 0 && (
        <ul className="film-grid diary-films">
          {films.map((film) => (
            <li key={film.id}>
              <Link to={`/movies/${film.id}`}><Poster movie={film} /><strong>{film.title}</strong></Link>
              {film.releaseDate && <p className="quiet">Comes out on {formatDate(film.releaseDate)}</p>}
              <Button aria-label={`Remove ${film.title} from your watchlist`} disabled={remove.busy} onClick={() => remove.run(film)}>Remove</Button>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
