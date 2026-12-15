import { Link } from 'react-router'

/** trail is the way to this page as [[name, path], ...]; page is this page. */
export default function Breadcrumbs({ trail = [['Home', '/']], page }) {
  return (
    <nav className="breadcrumbs" aria-label="Breadcrumbs">
      <ol>
        {trail.map(([name, to]) => <li key={to}><Link to={to}>{name}</Link></li>)}
        <li aria-current="page">{page}</li>
      </ol>
    </nav>
  )
}
