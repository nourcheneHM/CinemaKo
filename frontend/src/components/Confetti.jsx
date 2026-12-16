import { motion, useReducedMotion } from 'motion/react'
import { useState } from 'react'
import { createPortal } from 'react-dom'

const COLORS = ['var(--red-hot)', 'var(--brass)', 'var(--text)', 'var(--event)']
const PIECES = 48

const throwPiece = (_, i) => ({
  x: (Math.random() - 0.5) * 90, up: -15 - Math.random() * 40, down: 30 + Math.random() * 40,
  turn: (Math.random() - 0.5) * 1080, delay: Math.random() * 0.15, color: COLORS[i % COLORS.length],
})

/** One burst of torn ticket stubs. Decorative, and nothing at all for people who prefer less motion. */
export default function Confetti({ onDone }) {
  const [pieces] = useState(() => Array.from({ length: PIECES }, throwPiece))
  if (useReducedMotion()) return null
  return createPortal(
    <div className="confetti" aria-hidden="true">
      {pieces.map(({ x, up, down, turn, delay, color }, i) => (
        <motion.i key={i} style={{ background: color }} onAnimationComplete={i === 0 ? onDone : undefined}
          initial={{ x: 0, y: 0, rotate: 0, opacity: 1 }}
          animate={{ x: `${x}vw`, y: ['0vh', `${up}vh`, `${down}vh`], rotate: turn, opacity: [1, 1, 0] }}
          transition={{ duration: 2.4, delay, ease: 'easeOut', times: [0, 0.35, 1] }} />
      ))}
    </div>,
    document.body,
  )
}
