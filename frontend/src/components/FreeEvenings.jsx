import { t } from 'i18next'
import { Link } from 'react-router'
import { formatDay, formatTime } from '../format.js'
import { useFetch } from '../hooks.js'
import { comma, stored } from '../i18n.js'
import { Poster } from './Artwork.jsx'

/** Up to three showings the server picked: evenings without plans, genres they watch most. An extra, so nothing without any. */
export default function FreeEvenings() {
  const { data } = useFetch('/me/suggestions')
  if (!data?.length) return null
  return (
    <section aria-labelledby="free">
      <h2 id="free">{t('You’re free')}</h2>
      <ul className="free-evenings">
        {data.map((showing) => (
          <li key={showing.showtimeId}>
            <Link className="suggestion" to={`/movies/${showing.movieId}/showtimes/${showing.showtimeId}`}>
              <Poster movie={showing} />
              <span>
                <strong className="gold">{formatDay(showing.startsAt)}</strong>
                <strong>{showing.title}</strong>
                <span>{formatTime(showing.startsAt)}{comma()}{showing.hallName}</span>
                <span className="quiet">{t('Because you watch: {{genre}}', { genre: stored(showing.genre) })}</span>
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  )
}
