import { t } from 'i18next'
import { useId, useLayoutEffect, useRef } from 'react'
import { createPortal } from 'react-dom'
import { Button } from './Button.jsx'
import Icon from './Icon.jsx'

/** Open for as long as it is rendered. The browser keeps the focus inside and gives it back afterwards. */
export default function Dialog({ title, onClose, className = '', children }) {
  const ref = useRef(null)
  const titleId = useId()
  useLayoutEffect(() => {
    const dialog = ref.current
    dialog.showModal()
    return () => dialog.close()
  }, [])

  return createPortal(
    // A click on the dialog itself is a click on the dark area around it. React also calls onClose for the close()
    // above, when the dialog is already gone or open again.
    <dialog ref={ref} className={`dialog ${className}`} aria-labelledby={titleId}
      onClose={() => ref.current && !ref.current.open && onClose()} onClick={(event) => event.target === ref.current && onClose()}>
      <div className="dialog-body">
        <header>
          <h2 id={titleId}>{title}</h2>
          <Button className="round plain" aria-label={t('Close')} onClick={onClose}><Icon name="close" /></Button>
        </header>
        {children}
      </div>
    </dialog>,
    document.body,
  )
}

/** action is the text of the button that goes ahead, keep of the one that doesn't. */
export function ConfirmDialog({ title, action, keep = t('Cancel'), busy, error, onConfirm, onClose, children }) {
  return (
    <Dialog title={title} onClose={onClose}>
      {children}
      {error && <p className="notice error" role="alert">{error}</p>}
      <div className="actions end">
        <Button autoFocus onClick={onClose}>{keep}</Button>
        <Button className="primary" disabled={busy} onClick={onConfirm}>{action}</Button>
      </div>
    </Dialog>
  )
}
