import { useSearchParams } from 'react-router'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import { Button } from '../components/Button.jsx'
import FilmCard from '../components/FilmCard.jsx'
import { ComingSoon, comingNote, FilmGrid, NowShowing } from '../components/Programme.jsx'
import Status, { Empty, PosterSkeletons } from '../components/Status.jsx'
import { formatShort, matchesTitle } from '../format.js'
import { useProgramme } from '../hooks.js'

export default function Movies() {
  const programme = useProgramme()
  const [params, setParams] = useSearchParams()
  const query = params.get('q')
  return (
    <div className="page movies">
      <title>Movies | CinemaKo</title>
      <Breadcrumbs page="Movies" />
      {query ? <Results programme={programme} query={query} onClear={() => setParams({})} /> : (
        <>
          <h1 className="display">Movies</h1>
          <NowShowing programme={programme} List={FilmGrid} />
          {programme.data?.comingSoon.length > 0 && <ComingSoon films={programme.data.comingSoon} />}
        </>
      )}
    </div>
  )
}

function Results({ programme, query, onClear }) {
  const { nowShowing = [], comingSoon = [] } = programme.data ?? {}
  const found = [...nowShowing, ...comingSoon].filter((film) => matchesTitle(film, query))
  return (
    <>
      <div className="section-head">
        <h1>Films with “{query}”</h1>
        <Button onClick={onClear}>Show all movies</Button>
      </div>
      <Status of={programme} loading="Searching…"><PosterSkeletons /></Status>
      {programme.data && found.length === 0 && (
        <Empty icon="search" title="No film has this in its title" action={<Button className="primary" onClick={onClear}>Show all movies</Button>}>
          Check the spelling, or try a single word of the title.
        </Empty>
      )}
      <FilmGrid label="Results">
        {found.map((film) => (
          <FilmCard key={film.id} film={film} note={film.showtimes.length ? `Next: ${formatShort(film.showtimes[0].startsAt)}` : comingNote(film)} />
        ))}
      </FilmGrid>
    </>
  )
}
