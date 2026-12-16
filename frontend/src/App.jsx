import { t } from 'i18next'
import { lazy, Suspense, useEffect, useLayoutEffect, useRef, useSyncExternalStore, ViewTransition } from 'react'
import { useTranslation } from 'react-i18next'
import { Navigate, Outlet, Route, Routes, useLocation, useNavigate, useOutlet, useParams } from 'react-router'
import { getToken, setUnauthorizedHandler, subscribe } from './api.js'
import Footer from './components/Footer.jsx'
import Header from './components/Header.jsx'
import SiteNotice from './components/SiteNotice.jsx'
import { Skeleton } from './components/Status.jsx'
import TabBar, { BackToTop } from './components/TabBar.jsx'
import Toasts from './components/Toasts.jsx'
import { useUser } from './hooks.js'
import { useOnline } from './offline.js'
import { loadPreferences } from './preferences.js'
import Checkout from './pages/Checkout.jsx'
import { ConfirmEmail, ForgotPassword, ResetPassword, VerifyEmail } from './pages/EmailLinks.jsx'
import { ErrorBoundary, NotFound } from './pages/Errors.jsx'
import Events from './pages/Events.jsx'
import GiftCards from './pages/GiftCards.jsx'
import HallRequest from './pages/HallRequest.jsx'
import Home from './pages/Home.jsx'
import Login from './pages/Login.jsx'
import Me from './pages/me/Me.jsx'
import Movie from './pages/Movie.jsx'
import Movies from './pages/Movies.jsx'
import OfflineTickets from './pages/OfflineTickets.jsx'
import Seats from './pages/Seats.jsx'
import Snacks from './pages/Snacks.jsx'
import Success from './pages/Success.jsx'

// Visitors never need it
const Admin = lazy(() => import('./pages/admin/Admin.jsx'))

export default function App() {
  useTranslation() // draws everything again in the new language, and keeps what was typed and chosen
  return (
    <Routes>
      <Route element={<Root />}>
        <Route element={<Layout />}>
          <Route index element={<Home />} />
          <Route path="movies" element={<Movies />} />
          <Route path="movies/:movieId" element={<Movie />} />
          <Route path="movies/:movieId/showtimes/:showtimeId" element={<Seats />} />
          <Route path="events" element={<Events />} />
          <Route path="gift-cards" element={<GiftCards />} />
          <Route path="login" element={<Login key="login" />} />
          <Route path="register" element={<Login key="register" isNew />} />
          <Route path="forgot-password" element={<ForgotPassword />} />
          <Route path="reset-password" element={<ResetPassword />} />
          <Route path="confirm-email" element={<ConfirmEmail />} />
          <Route path="verify-email" element={<VerifyEmail />} />
          <Route element={<RequireLogin />}>
            <Route path="checkout/:bookingId" element={<Checkout />} />
            <Route path="checkout/:bookingId/snacks" element={<Snacks />} />
            <Route path="bookings/:bookingId/success" element={<Success />} />
            <Route path="private-hire" element={<HallRequest />} />
          </Route>
          <Route path="bookings" element={<Navigate to="/me/tickets" replace />} />
          <Route path="account/:tab?" element={<OldAccount />} />
          <Route path="*" element={<NotFound />} />
        </Route>
        <Route element={<RequireLogin />}>
          <Route path="me" element={<Navigate to="/me/week" replace />} />
          <Route path="me/:section" element={<Me />} />
          <Route path="admin/:section?" element={<Suspense fallback={<Skeleton className="skeleton-hall" />}><Admin /></Suspense>} />
        </Route>
      </Route>
    </Routes>
  )
}

function RequireLogin() {
  const location = useLocation()
  const user = useUser()
  const online = useOnline()
  // The login can't work either, and the one from before has usually ended
  if (!online && location.pathname.startsWith('/me')) return <OfflineTickets />
  return user ? <Outlet /> : <Navigate to="/login" replace state={{ from: location.pathname + location.search + location.hash }} />
}

/** Where the pages of the old account went. Emails already sent still link to them. */
const MOVED = { profile: 'settings', security: 'settings', calendar: 'week', diary: 'films', bookings: 'tickets', requests: 'hire' }

function OldAccount() {
  const { tab = 'profile' } = useParams()
  const { search } = useLocation()
  if (!Object.hasOwn(MOVED, tab)) return <NotFound />
  return <Navigate to={{ pathname: `/me/${MOVED[tab]}`, search, hash: tab === 'security' ? '#security' : '' }} replace />
}

/** What the website, the member area and the admin area share. */
function Root() {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const previousPath = useRef(pathname)
  const token = useSyncExternalStore(subscribe, getToken)
  useEffect(() => {
    if (token) loadPreferences()
  }, [token])

  useEffect(() => {
    setUnauthorizedHandler(() => navigate('/login', { state: { from: pathname, expired: true } }))
  }, [navigate, pathname])

  // Like a page load: screen readers continue from the new content
  useEffect(() => {
    if (previousPath.current === pathname) return
    previousPath.current = pathname
    document.getElementById('main')?.focus({ preventScroll: true })
  }, [pathname])

  return (
    <>
      <a className="skip-link" href="#main">{t('Skip to content')}</a>
      <SiteNotice />
      {/* Between the website, the member area and the admin area, everything changes */}
      <ViewTransition key={pathname.match(/^\/(me|admin)\b/)?.[1] ?? 'site'} enter="page" exit="page" default="none">
        <div><ErrorBoundary><Outlet /></ErrorBoundary></div>
      </ViewTransition>
      <Toasts />
    </>
  )
}

function Layout() {
  const { pathname } = useLocation()
  const page = useOutlet()
  // Before the page's own effects, which may scroll to a #section
  useLayoutEffect(() => { window.scrollTo({ top: 0, behavior: 'instant' }) }, [pathname])
  // While choosing seats and paying, the bottom of a phone screen belongs to the booking itself
  const isBooking = /\/showtimes\/|^\/checkout\//.test(pathname)
  return (
    <div className={isBooking ? 'site' : 'site has-tab-bar'}>
      <Header />
      <main id="main" tabIndex={-1}>
        {/* The browser fades from a picture of the old page to the new one. Older browsers simply switch. */}
        <ViewTransition key={pathname} enter="page" exit="page" default="none">
          <div><ErrorBoundary>{page}</ErrorBoundary></div>
        </ViewTransition>
      </main>
      <Footer />
      <BackToTop />
      {!isBooking && <TabBar />}
    </div>
  )
}
