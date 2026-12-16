import { t } from 'i18next'
import { AnimatePresence, motion } from 'motion/react'
import { useState } from 'react'
import { groupByDay } from '../format.js'
import { forward } from '../i18n.js'
import { Poster } from './Artwork.jsx'
import DateStrip from './DateStrip.jsx'
import { Times } from './FilmCard.jsx'

/** Film, date, time: three clicks to the seat picker. */
export default function QuickBook({ films }) {
  const [filmId, setFilmId] = useState(null)
  const [day, setDay] = useState(null)
  const film = films.find((f) => f.id === filmId)
  const days = film ? groupByDay(film.showtimes) : []
  const showtimes = days.find(([name]) => name === day)?.[1]

  return (
    <section className="quick-book" aria-labelledby="quick-book">
      <h2 id="quick-book">{t('Book in three clicks')}</h2>
      <div className="quick-steps">
        <Step name={t('Film')}>
          <div className="quick-films">
            {films.map((f) => (
              <motion.button key={f.id} type="button" className="quick-film" aria-pressed={f.id === filmId} aria-label={f.title} title={f.title}
                whileHover={{ y: -4 }} whileTap={{ scale: 0.95 }} onClick={() => { setFilmId(f.id); setDay(null) }}>
                <Poster movie={f} />
              </motion.button>
            ))}
          </div>
        </Step>
        <Step name={t('Date')} hint={!film && t('Choose a film to see its days')}>
          {film && <DateStrip days={days} value={day} onChange={setDay} />}
        </Step>
        <Step name={t('Time')} hint={!showtimes && (film ? t('Choose a day to see the times') : t('Then pick a time'))}>
          {showtimes && <Times movieId={filmId} showtimes={showtimes} />}
        </Step>
      </div>
    </section>
  )
}

function Step({ name, hint, children }) {
  return (
    <div className="quick-step">
      <h3>{name}</h3>
      <AnimatePresence mode="wait" initial={false}>
        <motion.div key={hint || 'ready'} initial={{ opacity: 0, x: 12 * forward() }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0 }} transition={{ duration: 0.18 }}>
          {hint ? <p className="quiet">{hint}</p> : children}
        </motion.div>
      </AnimatePresence>
    </div>
  )
}
