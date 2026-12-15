import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useRef, useState } from 'react'
import { Link, Navigate, NavLink, Outlet, Route, Routes, useLocation, useNavigate, useOutlet } from 'react-router'
import { setToken, setUnauthorizedHandler } from './api.js'
import { Button, ButtonLink } from './components/Button.jsx'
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
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const page = useOutlet()
  const main = useRef(null)
  const previousPath = useRef(pathname)

  useEffect(() => {
    setUnauthorizedHandler(() => navigate('/login', { state: { from: pathname, expired: true } }))
  }, [navigate, pathname])

  // Like a page load: screen readers continue from the new content
  useEffect(() => {
    if (previousPath.current === pathname) return
    previousPath.current = pathname
    main.current.focus({ preventScroll: true })
  }, [pathname])

  return (
    <>
      <a className="skip-link" href="#main">Skip to content</a>
      <Header key={pathname} />
      <main id="main" ref={main} tabIndex={-1}>
        <AnimatePresence mode="wait" initial={false} onExitComplete={() => window.scrollTo(0, 0)}>
          {/* The admin tabs change the path too, but stay one page */}
          <motion.div key={pathname.startsWith('/admin') ? '/admin' : pathname}
            initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0 }} transition={{ duration: 0.22 }}>
            {page}
          </motion.div>
        </AnimatePresence>
      </main>
      <footer className="site-footer">
        <p className="display">CinemaKo</p>
        <nav aria-label="Footer">
          <Link to="/">Films</Link>
          <Link to="/events">Events</Link>
          <Link to="/private-hire">Private hire</Link>
        </nav>
        <p className="quiet">Posters and film pictures from <a href="https://www.themoviedb.org" target="_blank" rel="noreferrer">TMDB</a>. This product uses the TMDB API but is not endorsed or certified by TMDB.</p>
      </footer>
    </>
  )
}

/** Keyed by path, so the phone menu closes when a link is followed. */
function Header() {
  const user = useUser()
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)

  function logOut() {
    setToken(null)
    navigate('/')
  }

  return (
    <header className={`site-header ${open ? 'is-open' : ''}`} onKeyDown={(event) => event.key === 'Escape' && setOpen(false)}>
      <Link className="brand display" to="/">Cinema<span>Ko</span></Link>
      <Button className="menu-button" aria-expanded={open} aria-controls="menu" onClick={() => setOpen(!open)}>{open ? 'Close' : 'Menu'}</Button>
      <nav id="menu" aria-label="Main">
        <NavLink to="/" end>Films</NavLink>
        <NavLink to="/events">Events</NavLink>
        <NavLink to="/private-hire">Private hire</NavLink>
        {user && <NavLink to="/bookings">My bookings</NavLink>}
        {user?.isAdmin && <NavLink to="/admin">Admin</NavLink>}
        {user
          ? <Button onClick={logOut}>Log out</Button>
          : <ButtonLink to="/login">Log in</ButtonLink>}
      </nav>
    </header>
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
