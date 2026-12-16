import { t } from 'i18next'
import { useEffect, useState } from 'react'
import { Button } from './Button.jsx'

const SEEN = 'introSeen'
const startedHere = window.location.pathname === '/' // whoever came for a film or a ticket gets that, not an opening

const isWanted = () => startedHere && !sessionStorage.getItem(SEEN) && !window.matchMedia('(prefers-reduced-motion: reduce)').matches

/** The projector starts: its beam crosses the dark and leaves the name behind. Once per visit; anything you do ends it. */
export default function Intro() {
  const [playing, setPlaying] = useState(isWanted)
  useEffect(() => {
    if (!playing) return
    sessionStorage.setItem(SEEN, '1')
    const stop = () => setPlaying(false)
    const events = ['keydown', 'wheel', 'touchmove', 'pointerdown']
    events.forEach((name) => window.addEventListener(name, stop, { passive: true }))
    return () => events.forEach((name) => window.removeEventListener(name, stop))
  }, [playing])

  if (!playing) return null
  return (
    <div className="intro" onAnimationEnd={(event) => event.animationName === 'intro-end' && setPlaying(false)}>
      <p className="intro-name display" aria-hidden="true"><span>Cinema<b>Ko</b></span></p>
      <div className="intro-beam" aria-hidden="true" />
      <Button onClick={() => setPlaying(false)}>{t('Skip the intro')}</Button>
    </div>
  )
}
