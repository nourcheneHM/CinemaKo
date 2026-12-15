import { motion } from 'motion/react'
import { useId } from 'react'

const weekday = new Intl.DateTimeFormat('en-GB', { weekday: 'short' })
const number = new Intl.DateTimeFormat('en-GB', { day: 'numeric' })
const month = new Intl.DateTimeFormat('en-GB', { month: 'short' })

/** days is what groupByDay returns; value is the day's name. */
export default function DateStrip({ days, value, onChange }) {
  const id = useId()
  return (
    <div className="date-strip" role="group" aria-label="Day">
      {days.map(([day, [{ startsAt }]]) => {
        const date = new Date(startsAt)
        return (
          <motion.button key={day} type="button" className="date" aria-pressed={day === value} aria-label={day}
            whileTap={{ scale: 0.94 }} onClick={() => onChange(day)}>
            {day === value && <motion.span className="date-marker" layoutId={id} transition={{ type: 'spring', stiffness: 420, damping: 36 }} />}
            <span>{weekday.format(date)}</span>
            <strong className="display">{number.format(date)}</strong>
            <span>{month.format(date)}</span>
          </motion.button>
        )
      })}
    </div>
  )
}
