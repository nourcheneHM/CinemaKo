import { useState } from 'react'
import { MIN_PASSWORD, strength, STRENGTH_NAMES } from '../password.js'
import Field from './Field.jsx'

/** A field for a new password with a strength meter, and with confirm a second one that must match. */
export default function NewPassword({ label = 'New password', name = 'newPassword', confirm = true }) {
  const [password, setPassword] = useState('')
  const score = strength(password)
  return (
    <>
      <div className="new-password">
        <Field label={label} name={name} type="password" autoComplete="new-password" minLength={MIN_PASSWORD} maxLength={72} required
          hint={`At least ${MIN_PASSWORD} characters. A few unrelated words work well.`} onChange={(event) => setPassword(event.target.value)} />
        <div className="strength" data-score={score}>
          <div aria-hidden="true">{[1, 2, 3, 4].map((step) => <span key={step} className={step <= score ? 'is-on' : ''} />)}</div>
          <p role="status">{password && `Strength: ${STRENGTH_NAMES[score]}`}</p>
        </div>
      </div>
      {confirm && (
        <Field label={`Repeat the ${label.toLowerCase()}`} name="confirmPassword" type="password" autoComplete="new-password" maxLength={72} required
          onInput={(event) => event.target.setCustomValidity(event.target.value === password ? '' : 'The two passwords aren’t the same')} />
      )}
    </>
  )
}
