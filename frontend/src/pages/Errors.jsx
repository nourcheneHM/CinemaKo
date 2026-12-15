import { Component } from 'react'
import { Button, ButtonLink } from '../components/Button.jsx'

/** The empty screen of a cinema between two films. */
function Screen({ code, title, children, actions }) {
  return (
    <div className="page lost">
      <title>{`${title} | CinemaKo`}</title>
      <div className="lost-screen" aria-hidden="true"><span className="display">{code}</span></div>
      <h1>{title}</h1>
      <p>{children}</p>
      <div className="actions">{actions}</div>
    </div>
  )
}

export function NotFound({ what = 'page' }) {
  return (
    <Screen code="404" title={`We can’t find this ${what}`}
      actions={<><ButtonLink className="primary" to="/movies">See all movies</ButtonLink><ButtonLink to="/">Go to the home page</ButtonLink></>}>
      The link may be old, or it may have a typing mistake.
    </Screen>
  )
}

/** Catches a crash while drawing a page. It is drawn again for every path, so going somewhere else recovers. */
export class ErrorBoundary extends Component {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  render() {
    if (!this.state.failed) return this.props.children
    return (
      <Screen code="Pause" title="This page stopped working"
        actions={<><Button className="primary" onClick={() => window.location.reload()}>Load it again</Button><a className="button" href="/">Go to the home page</a></>}>
        The mistake is ours. Your bookings and held seats are safe.
      </Screen>
    )
  }
}
