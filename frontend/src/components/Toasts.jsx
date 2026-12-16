import { t } from 'i18next'
import { AnimatePresence, motion } from 'motion/react'
import { useSyncExternalStore } from 'react'
import { dismiss, getToasts, subscribeToasts } from '../toast.js'
import Icon from './Icon.jsx'

export default function Toasts() {
  const toasts = useSyncExternalStore(subscribeToasts, getToasts)
  return (
    <ul className="toasts" role="status">
      <AnimatePresence>
        {toasts.map(({ id, text, action }) => (
          <motion.li key={id} layout initial={{ opacity: 0, y: 24 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, scale: 0.96 }} transition={{ duration: 0.2 }}>
            <p>{text}</p>
            {action && <button type="button" className="toast-action" onClick={() => { dismiss(id); action.run() }}>{action.name}</button>}
            <button type="button" aria-label={t('Dismiss')} onClick={() => dismiss(id)}><Icon name="close" /></button>
          </motion.li>
        ))}
      </AnimatePresence>
    </ul>
  )
}
