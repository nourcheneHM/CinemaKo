import { useRef, useState } from 'react'
import { Link, NavLink, useNavigate } from 'react-router'
import { formatShort, matchesTitle } from '../format.js'
import { useProgramme, useScrolled, useUser } from '../hooks.js'
import { MEMBER_LINKS } from '../member.js'
import { Poster } from './Artwork.jsx'
import { Button, ButtonLink } from './Button.jsx'
import Dialog from './Dialog.jsx'
import HeartButton from './HeartButton.jsx'
import Icon from './Icon.jsx'
import LogoutButton from './LogoutButton.jsx'

export const Brand = () => <Link className="brand display" to="/">Cinema<span>Ko</span></Link>

const MainLinks = () => (
  <>
    <NavLink to="/movies">Movies</NavLink>
    <NavLink to="/events">Events</NavLink>
    <NavLink to="/private-hire">Private hire</NavLink>
  </>
)

function AccountLinks({ user }) {
  return (
    <>
      {MEMBER_LINKS.map(([key, name]) => <NavLink key={key} to={`/me/${key}`}>{name}</NavLink>)}
      {user.isAdmin && <NavLink to="/admin">Admin</NavLink>}
      <LogoutButton />
    </>
  )
}

export default function Header() {
  const user = useUser()
  const small = useScrolled(24)
  const [open, setOpen] = useState(false)
  return (
    <header className={`site-header ${small ? 'is-small' : ''}`}>
      <Brand />
      <nav className="main-nav" aria-label="Main"><MainLinks /></nav>
      <Search />
      {user ? <AccountMenu user={user} /> : <ButtonLink className="log-in" to="/login">Log in</ButtonLink>}
      <Button className="round plain burger" aria-label="Menu" aria-haspopup="dialog" onClick={() => setOpen(true)}><Icon name="menu" /></Button>
      {open && (
        <Drawer onClose={() => setOpen(false)}>
          <Search onDone={() => setOpen(false)} />
          <nav aria-label="Main">
            <MainLinks />
            <hr />
            {user && <p className="quiet">Your account</p>}
            {user ? <AccountLinks user={user} /> : <ButtonLink className="primary" to="/login">Log in</ButtonLink>}
          </nav>
        </Drawer>
      )}
    </header>
  )
}

/** Slides in from the right. Following a link closes it. */
export function Drawer({ onClose, children }) {
  return (
    <Dialog title="Menu" className="drawer" onClose={onClose}>
      <div className="drawer-content" onClick={(event) => event.target.closest('a') && onClose()}>{children}</div>
    </Dialog>
  )
}

// The browser closes a popover by itself on Escape or a click elsewhere
function AccountMenu({ user }) {
  const menu = useRef(null)
  return (
    <>
      <Button className="account-button" popoverTarget="account-menu" aria-haspopup="true"><Icon name="user" /> Account <Icon name="down" /></Button>
      <nav id="account-menu" ref={menu} popover="auto" aria-label="Account" onClick={() => menu.current.hidePopover()}>
        <AccountLinks user={user} />
      </nav>
    </>
  )
}

/** Films by title. Enter opens the full results. onDone runs when the visitor has gone somewhere. */
function Search({ onDone = () => {} }) {
  const navigate = useNavigate()
  const [query, setQuery] = useState('')
  const [wanted, setWanted] = useState(false) // the films load when someone first uses the search
  const programme = useProgramme(wanted)
  const films = programme.data ? [...programme.data.nowShowing, ...programme.data.comingSoon] : []
  const found = query.trim() ? films.filter((film) => matchesTitle(film, query)).slice(0, 5) : []

  function leave() {
    setQuery('')
    document.activeElement?.blur()
    onDone()
  }

  return (
    <form className="search" role="search" onKeyDown={(event) => event.key === 'Escape' && query && (event.preventDefault(), setQuery(''))}
      onSubmit={(event) => {
        event.preventDefault()
        if (!query.trim()) return
        navigate(`/movies?q=${encodeURIComponent(query.trim())}`)
        leave()
      }}>
      <Icon name="search" />
      <input type="search" aria-label="Search films by title" placeholder="Search films" autoComplete="off" maxLength={100}
        value={query} onFocus={() => setWanted(true)} onChange={(event) => setQuery(event.target.value)} />
      {query.trim() && (
        // Keeps the focus in the field, because the list closes when the search loses it
        <div className="search-results" onPointerDown={(event) => event.preventDefault()}>
          <p className="sr-only" role="status">{programme.data && `${found.length} films found`}</p>
          <ul>
            {found.map((film) => (
              <li key={film.id}>
                <Link to={`/movies/${film.id}`} onClick={leave}>
                  <Poster movie={film} />
                  <span><strong>{film.title}</strong><small>{film.showtimes.length ? `Next: ${formatShort(film.showtimes[0].startsAt)}` : 'Coming soon'}</small></span>
                </Link>
                <HeartButton film={film} onLogin={leave} />
              </li>
            ))}
          </ul>
          {programme.data && found.length === 0 && <p className="quiet">No film has “{query.trim()}” in its title.</p>}
          {programme.error && <p className="quiet">{programme.error.message}</p>}
        </div>
      )}
    </form>
  )
}
