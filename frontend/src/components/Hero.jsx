import { t } from 'i18next'
import { AnimatePresence, motion, useReducedMotion } from 'motion/react'
import { useState } from 'react'
import { formatDay, formatDuration, formatTime } from '../format.js'
import { comma, stored } from '../i18n.js'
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
    <section className={`hero ${paused || busy ? 'is-paused' : ''}`} aria-roledescription="carousel" aria-label={t('Now showing')}
      onPointerEnter={(event) => event.pointerType === 'mouse' && setBusy(true)} onPointerLeave={() => setBusy(false)}
      onFocus={(event) => event.target.matches(':focus-visible') && setBusy(true)} onBlur={() => setBusy(false)}>
      <AnimatePresence>
        <motion.div key={film.id} className="hero-picture"
          initial={{ opacity: 0, scale: 1.06 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0 }} transition={{ duration: 0.9 }}>
          <Backdrop movie={film} />
          {!paused && <TrailerPreview movie={film} delay={1500} />}
        </motion.div>
      </AnimatePresence>

      <div className="hero-content">
        <AnimatePresence mode="wait" initial={false}>
          <motion.div key={film.id} className="hero-text" role="group" aria-roledescription="slide" aria-label={t('{{number}} of {{total}}', { number: index + 1, total: films.length })}
            initial={{ opacity: 0, y: 24 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -16 }} transition={{ duration: 0.35 }}>
            <h2 className="display">{film.title}</h2>
            <p className="hero-meta">{stored(film.genre)}{comma()}{formatDuration(film.durationMinutes)}</p>
            <p>{stored(film.description)}</p>
            <div className="actions">
              <ButtonLink className="primary" to={`/movies/${film.id}/showtimes/${showtime.id}`}>
                {t('Book {{day}}, {{time}}', { day: formatDay(showtime.startsAt), time: formatTime(showtime.startsAt) })}
              </ButtonLink>
              <TrailerButton movie={film} />
            </div>
          </motion.div>
        </AnimatePresence>

        <div className="hero-controls">
          {!still && (
            <Button className="round" aria-label={paused ? t('Play the film previews') : t('Pause the film previews')} onClick={() => setPaused(!paused)}>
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
