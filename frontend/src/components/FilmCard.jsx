import { motion } from 'motion/react'
import { Link } from 'react-router'
import { formatDuration, formatTime } from '../format.js'
import { Poster } from './Artwork.jsx'

/** A poster that lifts under the pointer. showtimes are the links below it; note replaces them for coming films. */
export default function FilmCard({ film, showtimes = [], note }) {
  return (
    <motion.li className="film-card" layout="position" initial={{ opacity: 0, y: 24 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: 0.35 }}>
      <motion.div whileHover="up" whileTap={{ scale: 0.98 }}>
        <Link to={`/movies/${film.id}`} className="film-card-link">
          <motion.div className="film-card-poster" variants={{ up: { y: -8 } }} transition={{ type: 'spring', stiffness: 320, damping: 22 }}>
            <Poster movie={film} />
          </motion.div>
          <h3>{film.title}</h3>
        </Link>
      </motion.div>
      <p className="quiet">{film.genre}, {formatDuration(film.durationMinutes)}</p>
      {note && <p className="gold">{note}</p>}
      {showtimes.length > 0 && <Times movieId={film.id} showtimes={showtimes} />}
    </motion.li>
  )
}

/** Showtimes as links to the seat picker. */
export function Times({ movieId, showtimes }) {
  return (
    <ul className="times">
      {showtimes.map((showtime) => (
        <li key={showtime.id}>
          <motion.div whileTap={{ scale: 0.95 }}>
            <Link to={`/movies/${movieId}/showtimes/${showtime.id}`}>
              <strong>{formatTime(showtime.startsAt)}</strong> <span>{showtime.hallName}</span>
            </Link>
          </motion.div>
        </li>
      ))}
    </ul>
  )
}
