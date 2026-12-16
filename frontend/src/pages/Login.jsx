import i18next, { t } from 'i18next'
import { Link, Navigate, useLocation } from 'react-router'
import { api, setToken } from '../api.js'
import { Poster } from '../components/Artwork.jsx'
import { Button } from '../components/Button.jsx'
import Field from '../components/Field.jsx'
import NewPassword from '../components/NewPassword.jsx'
import PasswordInput from '../components/PasswordInput.jsx'
import { useAction, useFetch, useUser } from '../hooks.js'
import { toast } from '../toast.js'
import { saveFilm } from '../watchlist.js'

/** Decoration behind the form. */
function PosterWall() {
  const movies = useFetch('/movies')
  return <div className="poster-wall" aria-hidden="true">{Array.from({ length: movies.data?.length ? 36 : 0 }, (_, i) => <Poster key={i} movie={movies.data[i % movies.data.length]} />)}</div>
}

export default function Login({ isNew = false }) {
  const { state } = useLocation()
  const user = useUser()
  const submit = useAction(async (form) => {
    const body = { email: form.get('email'), password: form.get('password'), ...(isNew && { language: i18next.language, theme: localStorage.getItem('theme') }) }
    setToken((await api(isNew ? '/auth/register' : '/auth/login', { method: 'POST', body })).token)
    toast(isNew ? t('Welcome to CinemaKo. Open the link in our email to start booking.') : t('You’re logged in.'))
    // They pressed a heart before logging in
    if (state?.saveId) saveFilm(state.saveId, true)
  })

  // Back to where they were, with the seats they had chosen
  if (user) return <Navigate to={state?.from ?? '/'} replace state={{ seatIds: state?.seatIds }} />

  return (
    <div className="login">
      <PosterWall />
      <div className="panel">
      <title>{`${isNew ? t('Create account') : t('Log in')} | CinemaKo`}</title>
      <h1>{isNew ? t('Create your account') : t('Log in')}</h1>
      {state?.expired && <p className="notice" role="status">{t('Your login has ended. Log in again to continue.')}</p>}
      <form onSubmit={(event) => { event.preventDefault(); submit.run(new FormData(event.target)) }}>
        <Field label={t('Email')} name="email" type="email" autoComplete="email" maxLength={254} required />
        {isNew ? <NewPassword label={t('Password')} name="password" confirm={false} />
          : <PasswordInput label={t('Password')} name="password" autoComplete="current-password" />}
        {submit.error && <p className="notice error" role="alert">{submit.error}</p>}
        <Button type="submit" className="primary" disabled={submit.busy}>{isNew ? t('Create account') : t('Log in')}</Button>
      </form>
      {!isNew && <p><Link to="/forgot-password">{t('Forgot your password?')}</Link></p>}
      <p>
        {isNew
          ? <>{t('Already have an account?')} <Link to="/login" state={state}>{t('Log in')}</Link></>
          : <>{t('New here?')} <Link to="/register" state={state}>{t('Create an account')}</Link></>}
      </p>
      </div>
    </div>
  )
}
