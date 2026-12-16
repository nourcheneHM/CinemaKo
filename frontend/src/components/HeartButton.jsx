import { t } from 'i18next'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { useUser } from '../hooks.js'
import { saveFilm, useWatchlist } from '../watchlist.js'
import { Button } from './Button.jsx'
import Icon from './Icon.jsx'

/** Saves a film to the watchlist. Visitors log in first and then find it saved, on the film's page. onLogin runs before they leave. */
export default function HeartButton({ film, withText = false, onLogin }) {
  const user = useUser()
  const navigate = useNavigate()
  const saved = useWatchlist()?.has(film.id) ?? false
  const [pops, setPops] = useState(0)

  function press() {
    if (user) {
      if (!saved) setPops(pops + 1)
      saveFilm(film.id, !saved)
      return
    }
    onLogin?.()
    navigate('/login', { state: { from: `/movies/${film.id}`, saveId: film.id } })
  }

  return (
    <Button className={withText ? 'heart' : 'heart round'} aria-pressed={saved} aria-label={`${t('Save to watchlist')}: ${film.title}`} onClick={press}>
      <span key={pops} className={pops ? 'pop' : undefined}><Icon name="heart" /></span>
      {withText && t('Save to watchlist')}
    </Button>
  )
}
