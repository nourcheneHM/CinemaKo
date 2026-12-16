import { t } from 'i18next'
import { motion } from 'motion/react'
import { useId } from 'react'
import { dateFormat, formatDay } from '../format.js'

/** days is what groupByDay returns; value is the key of the chosen day. */
export default function DateStrip({ days, value, onChange }) {
  const id = useId()
  return (
    <div className="date-strip" role="group" aria-label={t('Day')}>
      {days.map(([day, [{ startsAt }]]) => {
        const date = new Date(startsAt)
        return (
          <motion.button key={day} type="button" className="date" aria-pressed={day === value} aria-label={formatDay(startsAt)}
            whileTap={{ scale: 0.94 }} onClick={() => onChange(day)}>
            {day === value && <motion.span className="date-marker" layoutId={id} transition={{ type: 'spring', stiffness: 420, damping: 36 }} />}
            <span>{dateFormat({ weekday: 'short' }).format(date)}</span>
            <strong className="display">{date.getDate()}</strong>
            <span>{dateFormat({ month: 'short' }).format(date)}</span>
          </motion.button>
        )
      })}
    </div>
  )
}
