import { t } from 'i18next'
import { useEffect, useState } from 'react'
import { ButtonLink } from '../../components/Button.jsx'
import FilmCard from '../../components/FilmCard.jsx'
import { comingNote, FilmGrid } from '../../components/Programme.jsx'
import Status, { Empty, PosterSkeletons } from '../../components/Status.jsx'
import { formatShort } from '../../format.js'
import { useProgramme } from '../../hooks.js'
import { loadWatchlist, useWatchlist } from '../../watchlist.js'

export default function Watchlist() {
  const programme = useProgramme()
  const saved = useWatchlist()
  const [error, setError] = useState(null)
  useEffect(() => { loadWatchlist().catch(setError) }, [])

  function reload() {
    setError(null)
    programme.reload()
    loadWatchlist().catch(setError)
  }

  const films = programme.data && saved ? [...programme.data.nowShowing, ...programme.data.comingSoon].filter((film) => saved.has(film.id)) : undefined
  return (
    <>
      <Status of={{ data: films, error: programme.error ?? error, reload }} loading={t('Loading your watchlist…')}><PosterSkeletons /></Status>
      {films?.length === 0 && (
        <Empty icon="heart" title={t('Nothing saved yet')} action={<ButtonLink className="primary" to="/movies">{t('Find a film')}</ButtonLink>}>
          {t('Press the heart on any film to keep it here. It also appears in your week on the day it comes out.')}
        </Empty>
      )}
      {films?.length > 0 && (
        <FilmGrid label={t('Watchlist')}>
          {films.map((film) => <FilmCard key={film.id} film={film} note={film.showtimes.length ? t('Next: {{date}}', { date: formatShort(film.showtimes[0].startsAt) }) : comingNote(film)} />)}
        </FilmGrid>
      )}
    </>
  )
}
