import { AnimatePresence, motion, useReducedMotion } from 'motion/react'
import { useEffect, useState } from 'react'
import { formatDay, formatDuration, formatTime } from '../format.js'
import { Backdrop } from './Artwork.jsx'
import { Button, ButtonLink } from './Button.jsx'
import { TrailerButton, TrailerPreview } from './Trailer.jsx'

/** Full-width films that follow each other. The progress line is the clock: when it is full, the next film comes. */
export default function Hero({ films }) {
  const [index, setIndex] = useState(0)
  const [paused, setPaused] = useState(false)
  const [busy, setBusy] = useState(false) // someone is reading or using the controls
  const still = useReducedMotion()
  const film = films[index]
  const showtime = film.showtimes[0]

  return (
    <section className={`hero ${paused || busy ? 'is-paused' : ''}`} aria-roledescription="carousel" aria-label="Now showing"
      onPointerEnter={(event) => event.pointerType === 'mouse' && setBusy(true)} onPointerLeave={() => setBusy(false)}
      onFocus={(event) => event.target.matches(':focus-visible') && setBusy(true)} onBlur={() => setBusy(false)}>
      <AnimatePresence>
        <motion.div key={film.id} className="hero-picture"
          initial={{ opacity: 0, scale: 1.06 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0 }} transition={{ duration: 0.9 }}>
          <Backdrop movie={film} />
          {!still && !paused && <DelayedPreview film={film} />}
        </motion.div>
      </AnimatePresence>

      <div className="hero-content">
        <AnimatePresence mode="wait" initial={false}>
          <motion.div key={film.id} className="hero-text" role="group" aria-roledescription="slide" aria-label={`${index + 1} of ${films.length}`}
            initial={{ opacity: 0, y: 24 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -16 }} transition={{ duration: 0.35 }}>
            <h2 className="display">{film.title}</h2>
            <p className="hero-meta">{film.genre}, {formatDuration(film.durationMinutes)}</p>
            <p>{film.description}</p>
            <div className="actions">
              <ButtonLink className="primary" to={`/movies/${film.id}/showtimes/${showtime.id}`}>
                Book {formatDay(showtime.startsAt)}, {formatTime(showtime.startsAt)}
              </ButtonLink>
              <TrailerButton movie={film} />
            </div>
          </motion.div>
        </AnimatePresence>

        <div className="hero-controls">
          {!still && (
            <Button className="round" aria-label={paused ? 'Play the film previews' : 'Pause the film previews'} onClick={() => setPaused(!paused)}>
              <svg className="icon" viewBox="0 0 16 16" aria-hidden="true"><path d={paused ? 'M4 2.5v11l9-5.500z' : 'M3.500 2.500h3v11h-3zM9.500 2.500h3v11h-3z'} /></svg>
            </Button>
          )}
          <ul>
            {films.map((other, i) => (
              <li key={other.id}>
                <button type="button" className="hero-tab" aria-current={i === index} onClick={() => setIndex(i)}>
                  <span className="hero-progress">
                    {i === index && <span key={index} onAnimationEnd={() => setIndex((index + 1) % films.length)} />}
                  </span>
                  <span className="hero-tab-title">{other.title}</span>
                </button>
              </li>
            ))}
          </ul>
        </div>
      </div>
    </section>
  )
}

/** Only on large screens, to save phones the data, and not for people who skip straight past. */
function DelayedPreview({ film }) {
  const [ready, setReady] = useState(false)
  useEffect(() => {
    if (!window.matchMedia('(min-width: 60rem)').matches || navigator.connection?.saveData) return
    const timer = setTimeout(() => setReady(true), 1500)
    return () => clearTimeout(timer)
  }, [])
  return ready && <TrailerPreview movie={film} />
}
