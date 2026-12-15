import { useEffect, useRef } from 'react'
import { Link, Navigate, NavLink, Outlet, Route, Routes, useLocation, useNavigate } from 'react-router'
import { setToken, setUnauthorizedHandler } from './api.js'
import { useUser } from './hooks.js'
import Admin from './pages/Admin.jsx'
import Bookings from './pages/Bookings.jsx'
import Checkout from './pages/Checkout.jsx'
import Events from './pages/Events.jsx'
import HallRequest from './pages/HallRequest.jsx'
import Home from './pages/Home.jsx'
import Login from './pages/Login.jsx'
import Movie from './pages/Movie.jsx'
import Seats from './pages/Seats.jsx'
import Success from './pages/Success.jsx'

export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<Home />} />
        <Route path="movies/:movieId" element={<Movie />} />
        <Route path="movies/:movieId/showtimes/:showtimeId" element={<Seats />} />
        <Route path="events" element={<Events />} />
        <Route path="login" element={<Login key="login" />} />
        <Route path="register" element={<Login key="register" isNew />} />
        <Route element={<RequireLogin />}>
          <Route path="checkout/:bookingId" element={<Checkout />} />
          <Route path="bookings/:bookingId/success" element={<Success />} />
          <Route path="bookings" element={<Bookings />} />
          <Route path="private-hire" element={<HallRequest />} />
          <Route path="admin/:section?" element={<Admin />} />
        </Route>
        <Route path="*" element={<NotFound />} />
      </Route>
    </Routes>
  )
}

function RequireLogin() {
  const location = useLocation()
  return useUser() ? <Outlet /> : <Navigate to="/login" replace state={{ from: location.pathname }} />
}

function Layout() {
  const user = useUser()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const main = useRef(null)
  const previousPath = useRef(pathname)

  useEffect(() => {
    setUnauthorizedHandler(() => navigate('/login', { state: { from: pathname, expired: true } }))
  }, [navigate, pathname])

  // Like a page load: start at the top and let screen readers continue from the new content
  useEffect(() => {
    if (previousPath.current === pathname) return
    previousPath.current = pathname
    window.scrollTo(0, 0)
    main.current.focus({ preventScroll: true })
  }, [pathname])

  function logOut() {
    setToken(null)
    navigate('/')
  }

  return (
    <>
      <a className="skip-link" href="#main">Skip to content</a>
      <header className="site-header">
        <Link className="brand" to="/">CinemaKo</Link>
        <nav aria-label="Main">
          <NavLink to="/" end>Films</NavLink>
          <NavLink to="/events">Events</NavLink>
          <NavLink to="/private-hire">Private hire</NavLink>
          {user && <NavLink to="/bookings">My bookings</NavLink>}
          {user?.isAdmin && <NavLink to="/admin">Admin</NavLink>}
          {user
            ? <button type="button" className="link" onClick={logOut}>Log out</button>
            : <NavLink to="/login">Log in</NavLink>}
        </nav>
      </header>
      <main id="main" ref={main} tabIndex={-1}>
        <Outlet />
      </main>
    </>
  )
}

function NotFound() {
  return (
    <div className="page">
      <title>Page not found | CinemaKo</title>
      <h1>This page doesn’t exist</h1>
      <p><Link to="/">See what’s showing</Link></p>
    </div>
  )
}
