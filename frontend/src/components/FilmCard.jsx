import { motion } from 'motion/react'
import { useState, ViewTransition } from 'react'
import { Link } from 'react-router'
import { formatDuration, formatTime } from '../format.js'
import { comma, stored } from '../i18n.js'
import { Poster } from './Artwork.jsx'
import HeartButton from './HeartButton.jsx'
import { TrailerPreview } from './Trailer.jsx'

/** A poster that lifts under the pointer and plays its trailer when the mouse stays on it. showtimes are the links below it; note replaces them for coming films. */
export default function FilmCard({ film, showtimes = [], note }) {
  const [hovered, setHovered] = useState(false)
  return (
    <motion.li className="film-card" layout="position" initial={{ opacity: 0, y: 24 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: 0.35 }}>
      <motion.div className="film-card-top" whileHover="up" whileTap={{ scale: 0.98 }}>
        <Link to={`/movies/${film.id}`} state={{ film }} className="film-card-link"
          onPointerEnter={(event) => setHovered(event.pointerType === 'mouse')} onPointerLeave={() => setHovered(false)}>
          <motion.div className="film-card-poster" variants={{ up: { y: -8 } }} transition={{ type: 'spring', stiffness: 320, damping: 22 }}>
            {/* Grows into the poster of the film's page */}
            <ViewTransition name={`film-${film.id}`} share="film" default="none"><Poster movie={film} /></ViewTransition>
            {hovered && <TrailerPreview movie={film} delay={600} />}
          </motion.div>
          <h3>{film.title}</h3>
        </Link>
        <HeartButton film={film} />
      </motion.div>
      <p className="quiet">{stored(film.genre)}{comma()}{formatDuration(film.durationMinutes)}</p>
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
