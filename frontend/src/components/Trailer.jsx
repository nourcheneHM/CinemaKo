import { useEffect, useRef, useState } from 'react'
import { youtubeId } from '../format.js'
import { Button } from './Button.jsx'

const YOUTUBE = 'https://www.youtube-nocookie.com'

/** A button that opens the trailer, with sound, over the page. */
export function TrailerButton({ movie, className }) {
  const dialog = useRef(null)
  const [open, setOpen] = useState(false)
  const id = youtubeId(movie.trailerUrl)
  useEffect(() => {
    if (open) dialog.current.showModal()
  }, [open])

  if (!movie.trailerUrl) return null
  if (!id) return <a className="button" href={movie.trailerUrl} target="_blank" rel="noreferrer">Watch the trailer (opens a new tab)</a>
  return (
    <>
      <Button className={className} onClick={() => setOpen(true)}><PlayIcon /> Watch the trailer</Button>
      {open && (
        // A click on the dialog itself is a click on the dark area around the film
        <dialog ref={dialog} className="trailer-dialog" aria-label={`Trailer for ${movie.title}`}
          onClose={() => setOpen(false)} onClick={(event) => event.target === dialog.current && dialog.current.close()}>
          <div>
            <Button onClick={() => dialog.current.close()}>Close</Button>
            <iframe src={`${YOUTUBE}/embed/${id}?autoplay=1&rel=0`} title={`Trailer for ${movie.title}`}
              allow="autoplay; encrypted-media; picture-in-picture; fullscreen" />
          </div>
        </dialog>
      )}
    </>
  )
}

/** The trailer without sound or controls, behind the hero text. Stays invisible until it really plays. */
export function TrailerPreview({ movie }) {
  const frame = useRef(null)
  const [playing, setPlaying] = useState(false)
  const id = youtubeId(movie.trailerUrl)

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

  if (!id) return null
  return (
    <div className={`hero-trailer ${playing ? 'is-playing' : ''}`} aria-hidden="true">
      <iframe ref={frame} tabIndex={-1} title="" allow="autoplay"
        src={`${YOUTUBE}/embed/${id}?autoplay=1&mute=1&controls=0&playsinline=1&rel=0&iv_load_policy=3&enablejsapi=1&start=${START}`}
        onLoad={() => frame.current.contentWindow.postMessage('{"event":"listening"}', YOUTUBE)} />
    </div>
  )
}
const START = 12 // seconds, past the studio logos

export const PlayIcon = () => <svg className="icon" viewBox="0 0 16 16" aria-hidden="true"><path d="M4 2.5v11l9-5.500z" /></svg>
