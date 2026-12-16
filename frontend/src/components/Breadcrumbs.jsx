import { t } from 'i18next'
import { Link } from 'react-router'
import { mark } from '../i18n.js'

/** trail is the way to this page after Home, as [[name, path], ...]; page is this page, already translated. */
export default function Breadcrumbs({ trail = [], page }) {
  return (
    <nav className="breadcrumbs" aria-label={t('Breadcrumbs')}>
      <ol>
        {[[mark('Home'), '/'], ...trail].map(([name, to]) => <li key={to}><Link to={to}>{t(name)}</Link></li>)}
        <li aria-current="page">{page}</li>
      </ol>
    </nav>
  )
}
