import { t } from 'i18next'
import { useEffect, useRef, useState } from 'react'
import { forward } from '../i18n.js'
import { Button } from './Button.jsx'

/** Cards in one row that scrolls sideways. The arrows are extra; touch, trackpad and Tab work without them. */
export default function Rail({ label, children }) {
  const track = useRef(null)
  const [scrolls, setScrolls] = useState(false)
  useEffect(() => {
    const row = track.current // the ref is already empty when the page is being left
    const observer = new ResizeObserver(() => setScrolls(row.scrollWidth > row.clientWidth + 1))
    // The cards too, because another day can have more films
    for (const element of [row, ...row.children]) observer.observe(element)
    return () => observer.disconnect()
  }, [children])
  const move = (direction) => track.current.scrollBy({ left: direction * forward() * track.current.clientWidth * 0.8, behavior: 'smooth' })
  return (
    <div className="rail">
      <ul className="rail-track" ref={track} aria-label={label}>{children}</ul>
      {scrolls && <div className="rail-arrows">
        <Button className="round" aria-label={t('Back in {{list}}', { list: label })} onClick={() => move(-1)}><Arrow d="M10 3 5 8l5 5" /></Button>
        <Button className="round" aria-label={t('Forward in {{list}}', { list: label })} onClick={() => move(1)}><Arrow d="m6 3 5 5-5 5" /></Button>
      </div>}
    </div>
  )
}

const Arrow = ({ d }) => <svg className="icon line is-arrow" viewBox="0 0 16 16" aria-hidden="true"><path d={d} /></svg>
