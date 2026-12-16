import { t } from 'i18next'
import { useSearchParams } from 'react-router'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import { Button } from '../components/Button.jsx'
import FilmCard from '../components/FilmCard.jsx'
import { ComingSoon, comingNote, FilmGrid, NowShowing } from '../components/Programme.jsx'
import Icon from '../components/Icon.jsx'
import Status, { Empty, PosterSkeletons } from '../components/Status.jsx'
import { formatShort, matchesTitle } from '../format.js'
import { useProgramme } from '../hooks.js'
import { byMood, MOODS } from '../moods.js'

export default function Movies() {
  const programme = useProgramme()
  const [params, setParams] = useSearchParams()
  const query = params.get('q')
  const mood = Object.hasOwn(MOODS, params.get('mood') ?? '') ? params.get('mood') : null
  const films = byMood(programme.data, mood)
  const found = films && films.nowShowing.length + films.comingSoon.length
  const choose = (next) => setParams(next ? { mood: next } : {}, { replace: true })
  return (
    <div className="page movies">
      <title>{`${t('Movies')} | CinemaKo`}</title>
      <Breadcrumbs page={t('Movies')} />
      {query ? <Results programme={programme} query={query} onClear={() => setParams({})} /> : (
        <>
          <h1 className="display">{t('Movies')}</h1>
          <MoodFilter mood={mood} found={found} onChange={choose} />
          {mood && found === 0 && (
            <Empty icon={MOODS[mood][1]} title={t('No film for this mood right now')} action={<Button className="primary" onClick={() => choose(null)}>{t('Show all movies')}</Button>}>
              {t('Try another mood, or see everything that’s on.')}
            </Empty>
          )}
          {(!mood || films?.nowShowing.length > 0) && <NowShowing programme={{ ...programme, data: films }} List={FilmGrid} />}
          {films?.comingSoon.length > 0 && <ComingSoon films={films.comingSoon} />}
        </>
      )}
    </div>
  )
}

/** One mood at a time; pressing it again shows every film. It is in the address, so a link keeps it. */
function MoodFilter({ mood, found, onChange }) {
  return (
    <div className="moods" role="group" aria-labelledby="moods">
      <h2 id="moods">{t('What are you in the mood for?')}</h2>
      <div>
        {Object.entries(MOODS).map(([key, [name, icon]]) => (
          <Button key={key} className="mood" aria-pressed={key === mood} onClick={() => onChange(key === mood ? null : key)}><Icon name={icon} /> {t(name)}</Button>
        ))}
      </div>
      <p className="sr-only" role="status">{mood && found !== undefined && t('{{count}} films found', { count: found })}</p>
    </div>
  )
}

function Results({ programme, query, onClear }) {
  const { nowShowing = [], comingSoon = [] } = programme.data ?? {}
  const found = [...nowShowing, ...comingSoon].filter((film) => matchesTitle(film, query))
  return (
    <>
      <div className="section-head">
        <h1>{t('Films with “{{query}}”', { query })}</h1>
        <Button onClick={onClear}>{t('Show all movies')}</Button>
      </div>
      <Status of={programme} loading={t('Searching…')}><PosterSkeletons /></Status>
      {programme.data && found.length === 0 && (
        <Empty icon="search" title={t('No film has this in its title')} action={<Button className="primary" onClick={onClear}>{t('Show all movies')}</Button>}>
          {t('Check the spelling, or try a single word of the title.')}
        </Empty>
      )}
      <FilmGrid label={t('Results')}>
        {found.map((film) => (
          <FilmCard key={film.id} film={film} note={film.showtimes.length ? t('Next: {{date}}', { date: formatShort(film.showtimes[0].startsAt) }) : comingNote(film)} />
        ))}
      </FilmGrid>
    </>
  )
}
