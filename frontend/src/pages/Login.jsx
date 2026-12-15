import { Link, Navigate, useLocation } from 'react-router'
import { api, setToken } from '../api.js'
import { Poster } from '../components/Artwork.jsx'
import { Button } from '../components/Button.jsx'
import Field from '../components/Field.jsx'
import { useAction, useFetch, useUser } from '../hooks.js'

/** Decoration behind the form. */
function PosterWall() {
  const movies = useFetch('/movies')
  return <div className="poster-wall" aria-hidden="true">{Array.from({ length: movies.data?.length ? 36 : 0 }, (_, i) => <Poster key={i} movie={movies.data[i % movies.data.length]} />)}</div>
}

export default function Login({ isNew = false }) {
  const { state } = useLocation()
  const user = useUser()
  const submit = useAction(async (form) => {
    const body = { email: form.get('email'), password: form.get('password') }
    setToken((await api(isNew ? '/auth/register' : '/auth/login', { method: 'POST', body })).token)
  })

  // Back to where they were, with the seats they had chosen
  if (user) return <Navigate to={state?.from ?? '/'} replace state={{ seatIds: state?.seatIds }} />

  return (
    <div className="login">
      <PosterWall />
      <div className="panel">
      <title>{`${isNew ? 'Create account' : 'Log in'} | CinemaKo`}</title>
      <h1>{isNew ? 'Create your account' : 'Log in'}</h1>
      {state?.expired && <p className="notice" role="status">Your login has ended. Log in again to continue.</p>}
      <form onSubmit={(event) => { event.preventDefault(); submit.run(new FormData(event.target)) }}>
        <Field label="Email" name="email" type="email" autoComplete="email" maxLength={254} required />
        <Field label="Password" name="password" type="password" autoComplete={isNew ? 'new-password' : 'current-password'}
          minLength={isNew ? 8 : undefined} maxLength={72} hint={isNew && 'At least 8 characters'} required />
        {submit.error && <p className="notice error" role="alert">{submit.error}</p>}
        <Button type="submit" className="primary" disabled={submit.busy}>{isNew ? 'Create account' : 'Log in'}</Button>
      </form>
      <p>
        {isNew
          ? <>Already have an account? <Link to="/login" state={state}>Log in</Link></>
          : <>New here? <Link to="/register" state={state}>Create an account</Link></>}
      </p>
      </div>
    </div>
  )
}
