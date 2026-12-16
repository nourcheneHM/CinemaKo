import { t } from 'i18next'
import { useEffect, useRef, useState } from 'react'
import { youtubeId } from '../format.js'
import { Button } from './Button.jsx'
import Icon from './Icon.jsx'

const YOUTUBE = 'https://www.youtube-nocookie.com'

/** A button that opens the trailer, with sound, over the whole page. */
export function TrailerButton({ movie, className }) {
  const [open, setOpen] = useState(false)
  const id = youtubeId(movie.trailerUrl)
  if (!movie.trailerUrl) return null
  if (!id) return <a className="button" href={movie.trailerUrl} target="_blank" rel="noreferrer">{t('Watch the trailer (opens a new tab)')}</a>
  return (
    <>
      <Button className={className} onClick={() => setOpen(true)}><PlayIcon /> {t('Watch the trailer')}</Button>
      {open && <TrailerDialog id={id} title={t('Trailer for {{title}}', { title: movie.title })} onClose={() => setOpen(false)} />}
    </>
  )
}

function TrailerDialog({ id, title, onClose }) {
  const dialog = useRef(null)
  const tabbed = useRef(false)

  useEffect(() => {
    dialog.current.showModal()
    // After a click on the video, YouTube would get the keys and Esc would do nothing. Who used Tab meant to go there.
    function takeFocusBack() {
      if (!tabbed.current) setTimeout(() => document.activeElement?.tagName === 'IFRAME' && dialog.current?.focus())
    }
    window.addEventListener('blur', takeFocusBack)
    return () => window.removeEventListener('blur', takeFocusBack)
  }, [])

  return (
    // A click on the dialog itself is a click on the dark area around the film
    <dialog ref={dialog} className="trailer-dialog" aria-label={title} tabIndex={-1} onClose={onClose}
      onKeyDown={(event) => { tabbed.current = event.key === 'Tab' }} onClick={(event) => event.target === dialog.current && dialog.current.close()}>
      <Button className="round" aria-label={t('Close the trailer')} onClick={() => dialog.current.close()}><Icon name="close" /></Button>
      <iframe src={`${YOUTUBE}/embed/${id}?autoplay=1&rel=0`} title={title} onPointerEnter={() => { tabbed.current = false }}
        allow="autoplay; encrypted-media; picture-in-picture; fullscreen" />
    </dialog>
  )
}

/**
 * The trailer without sound or controls, over a picture of the film, after delay ms. Only on large screens, to save
 * phones the data, and not for people who skip straight past or don't want things to move.
 */
export function TrailerPreview({ movie, delay }) {
  const [ready, setReady] = useState(false)
  const id = youtubeId(movie.trailerUrl)
  useEffect(() => {
    if (!window.matchMedia('(min-width: 60rem) and (prefers-reduced-motion: no-preference)').matches || navigator.connection?.saveData) return
    const timer = setTimeout(() => setReady(true), delay)
    return () => clearTimeout(timer)
  }, [delay])
  return id && ready && <SilentPlayer id={id} />
}

/** Stays invisible until it really plays. */
function SilentPlayer({ id }) {
  const frame = useRef(null)
  const [playing, setPlaying] = useState(false)

  useEffect(() => {
    function onMessage(event) {
      if (event.origin !== YOUTUBE || event.source !== frame.current?.contentWindow) return
      const { info } = JSON.parse(event.data)
      // Wait until a second has played: the player shows its own title bar first
      if (info?.currentTime > START + 1) setPlaying(true)
    }
    window.addEventListener('message', onMessage)
    return () => window.removeEventListener('message', onMessage)
  }, [])

  return (
    <div className={`trailer-preview ${playing ? 'is-playing' : ''}`} aria-hidden="true">
      <iframe ref={frame} tabIndex={-1} title="" allow="autoplay"
        src={`${YOUTUBE}/embed/${id}?autoplay=1&mute=1&controls=0&playsinline=1&rel=0&iv_load_policy=3&enablejsapi=1&start=${START}`}
        onLoad={() => frame.current.contentWindow.postMessage('{"event":"listening"}', YOUTUBE)} />
    </div>
  )
}
const START = 12 // seconds, past the studio logos

export const PlayIcon = () => <svg className="icon" viewBox="0 0 16 16" aria-hidden="true"><path d="M4 2.5v11l9-5.500z" /></svg>
