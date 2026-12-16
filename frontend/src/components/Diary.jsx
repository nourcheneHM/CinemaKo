import { t } from 'i18next'
import { useState } from 'react'
import { Trans } from 'react-i18next'
import { Link } from 'react-router'
import { api } from '../api.js'
import { recap } from '../diary.js'
import { formatDate, formatDuration } from '../format.js'
import { useAction } from '../hooks.js'
import { comma, stored } from '../i18n.js'
import { Poster } from './Artwork.jsx'
import { ButtonLink } from './Button.jsx'
import StarInput from './StarInput.jsx'
import Status, { Empty, PosterSkeletons } from './Status.jsx'

/** Films they saw with us, their own stars, and what the year looked like. */
export default function Diary({ diary }) {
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
      <Status of={diary} loading={t('Loading your diary…')}><PosterSkeletons /></Status>
      {diary.data?.length === 0 && (
        <Empty icon="film" title={t('No films yet')} action={<ButtonLink className="primary" to="/movies">{t('See what’s showing')}</ButtonLink>}>
          {t('Every film you see with us is kept here, with your own stars.')}
        </Empty>
      )}
      {summary && (
        <>
          <section aria-labelledby="recap">
            <div className="section-head">
              <h2 id="recap">{t('Your {{year}} at the cinema', { year })}</h2>
              {years.length > 1 && (
                <label className="recap-year">{t('Year')}
                  <select value={year} onChange={(event) => setChosen(Number(event.target.value))}>{years.map((y) => <option key={y}>{y}</option>)}</select>
                </label>
              )}
            </div>
            <Recap {...summary} />
          </section>
          <section aria-labelledby="seen">
            <div className="section-head"><h2 id="seen">{t('Films you’ve seen')}</h2><p className="quiet">{t('Only you can see these stars.')}</p></div>
            {rate.error && <p className="notice error" role="alert">{rate.error}</p>}
            <ul className="film-grid diary-films">
              {summary.shows.map((show) => (
                <li key={show.showtimeId}>
                  <Link to={`/movies/${show.movieId}`}><Poster movie={show} /><strong>{show.title}</strong></Link>
                  <p className="quiet">{formatDate(show.startsAt)}{comma()}{show.hallName}</p>
                  <StarInput legend={t('Your stars for {{title}}, {{date}}', { title: show.title, date: formatDate(show.startsAt) })} name={`stars-${show.showtimeId}`} value={show.stars} onChange={(stars) => rate.run(show, stars)} />
                </li>
              ))}
            </ul>
          </section>
        </>
      )}
    </>
  )
}

const components = { b: <b /> }

/** The year in marquee lettering. Gold is what is theirs. */
function Recap({ films, shows, minutes, genre, hall, best }) {
  return (
    <p className="recap display">
      <Trans i18nKey="<b>{{films}}</b> and <b>{{time}}</b> in the dark." components={components}
        values={{ films: t('{{count}} films', { count: films }) + (shows.length > films ? ` (${t('{{count}} visits', { count: shows.length })})` : ''), time: formatDuration(minutes) }} />
      {' '}<Trans i18nKey="Mostly <b>{{genre}}</b>, mostly in <b>{{hall}}</b>." components={components} values={{ genre: stored(genre).toLowerCase(), hall }} />
      {best && <>{' '}<Trans i18nKey="Nothing beat <b>{{title}}</b>." components={components} values={{ title: best.title }} /></>}
    </p>
  )
}
