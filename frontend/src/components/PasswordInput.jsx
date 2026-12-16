import { t } from 'i18next'
import { useEffect, useId, useRef, useState } from 'react'
import { Button } from './Button.jsx'
import Icon from './Icon.jsx'

/** Every password field, with a button to show what was typed. props go to the input; pass autoComplete. */
export default function PasswordInput({ label, hint, ...props }) {
  const id = useId()
  const input = useRef(null)
  const [shown, setShown] = useState(false)

  // Hidden again once the form is sent, in case the page stays open with an error
  useEffect(() => {
    const form = input.current.form
    const hide = () => setShown(false)
    form?.addEventListener('submit', hide)
    return () => form?.removeEventListener('submit', hide)
  }, [])

  return (
    // Not a label around everything, as in Field: the button's name would become part of the field's name
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <div className="password">
        <input ref={input} id={id} type={shown ? 'text' : 'password'} maxLength={72} required
          autoCapitalize="none" spellCheck={false} aria-describedby={hint && `${id}-hint`} {...props} />
        <Button className="round plain" aria-label={shown ? t('Hide password') : t('Show password')} aria-pressed={shown} aria-controls={id}
          onClick={() => setShown(!shown)}><Icon name={shown ? 'eyeOff' : 'eye'} /></Button>
      </div>
      {hint && <small id={`${id}-hint`}>{hint}</small>}
    </div>
  )
}
