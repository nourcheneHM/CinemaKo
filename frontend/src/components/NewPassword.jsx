import { t } from 'i18next'
import { useState } from 'react'
import { MIN_PASSWORD, strength, STRENGTH_NAMES } from '../password.js'
import PasswordInput from './PasswordInput.jsx'

/** A field for a new password with a strength meter, and with confirm a second one that must match. */
export default function NewPassword({ label = t('New password'), name = 'newPassword', confirm = true }) {
  const [password, setPassword] = useState('')
  const score = strength(password)
  return (
    <>
      <div className="new-password">
        <PasswordInput label={label} name={name} autoComplete="new-password" minLength={MIN_PASSWORD}
          hint={t('At least {{count}} characters. A few unrelated words work well.', { count: MIN_PASSWORD })} onChange={(event) => setPassword(event.target.value)} />
        <div className="strength" data-score={score}>
          <div aria-hidden="true">{[1, 2, 3, 4].map((step) => <span key={step} className={step <= score ? 'is-on' : ''} />)}</div>
          <p role="status">{password && t('Strength: {{strength}}', { strength: t(STRENGTH_NAMES[score]) })}</p>
        </div>
      </div>
      {confirm && (
        <PasswordInput label={t('Repeat the new password')} name="confirmPassword" autoComplete="new-password"
          onInput={(event) => event.target.setCustomValidity(event.target.value === password ? '' : t('The two passwords aren’t the same'))} />
      )}
    </>
  )
}
