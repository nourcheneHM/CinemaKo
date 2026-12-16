import i18next, { t } from 'i18next'
import { useEffect, useRef, useState } from 'react'
import { drawFoilTicket } from '../foil.js'
import { useFetch } from '../hooks.js'
import { forward } from '../i18n.js'
import { backdropUrl, posterUrl } from './Artwork.jsx'

/**
 * A ticket to keep after paying, in the colours of the film. What you see is the picture you save, with foil on top that
 * catches the light: once by itself, then wherever the pointer is.
 */
export default function FoilTicket({ booking }) {
  const film = useFetch(`/movies/${booking.movieId}`)
  const card = useRef(null)
  const [ticket, setTicket] = useState(null)
  const language = i18next.language
  const isReady = Boolean(film.data ?? film.error)
  const picture = film.data && (posterUrl(film.data) ?? backdropUrl(film.data))

  useEffect(() => {
    if (!isReady) return
    let url
    let stopped = false
    drawFoilTicket(booking, picture, forward() < 0).then(({ blob, colours }) => {
      if (stopped) return
      url = URL.createObjectURL(blob)
      setTicket({ url, colours })
    }, () => setTicket(false)) // the real ticket is below; this one is a present
    return () => {
      stopped = true
      URL.revokeObjectURL(url)
    }
    // Drawn again in another language. The booking is a new object on every poll, but a paid one doesn't change
    // oxlint-disable-next-line react/exhaustive-deps
  }, [booking.id, picture, isReady, language])

  function tilt({ clientX, clientY }) {
    const box = card.current.getBoundingClientRect()
    card.current.style.setProperty('--x', (clientX - box.left) / box.width)
    card.current.style.setProperty('--y', (clientY - box.top) / box.height)
  }
  function rest() {
    card.current.style.removeProperty('--x')
    card.current.style.removeProperty('--y')
  }

  if (ticket === false) return null
  if (!ticket) return <div className="foil-ticket" aria-hidden="true" />
  return (
    <figure className="foil-ticket">
      <div className="foil-card" ref={card} onPointerMove={tilt} onPointerLeave={rest}
        style={{ '--foil-1': ticket.colours[0], '--foil-2': ticket.colours[1], '--shape': `url(${ticket.url})` }}>
        <img src={ticket.url} width="1200" height="600" alt={t('Souvenir ticket for {{title}}', { title: booking.movieTitle })} />
        <i className="foil" aria-hidden="true" />
      </div>
      <figcaption>
        <p className="quiet">{t('A ticket to keep, in the colours of the film. The one with your code is below.')}</p>
        <a className="button" href={ticket.url} download={`cinemako-souvenir-${booking.id}.png`}>{t('Save as a picture')}</a>
      </figcaption>
    </figure>
  )
}
