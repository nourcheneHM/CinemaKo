import { t } from 'i18next'
import { Trans } from 'react-i18next'
import { Link } from 'react-router'
import { CONTACT, HOURS, SOCIAL } from '../site.js'
import Icon from './Icon.jsx'

export default function Footer() {
  return (
    <footer className="site-footer">
      <div className="footer-columns">
        <div>
          <p className="display">CinemaKo</p>
          <nav aria-label={t('Footer')}>
            <Link to="/movies">{t('Movies')}</Link>
            <Link to="/events">{t('Events')}</Link>
            <Link to="/private-hire">{t('Private hire')}</Link>
            <Link to="/gift-cards">{t('Gift cards')}</Link>
            <Link to="/#faq">{t('Questions')}</Link>
          </nav>
        </div>
        <section aria-labelledby="footer-contact">
          <h2 id="footer-contact">{t('Contact')}</h2>
          <address>
            {CONTACT.address.map((line) => <bdi key={line}>{line}</bdi>)}
            <a href={`tel:${CONTACT.phone.replaceAll(' ', '')}`} dir="ltr">{CONTACT.phone}</a>
            <a href={`mailto:${CONTACT.email}`}>{CONTACT.email}</a>
          </address>
        </section>
        <section aria-labelledby="footer-hours">
          <h2 id="footer-hours">{t('Opening hours')}</h2>
          <dl>{HOURS.map(([days, from, to]) => <div key={days}><dt>{t(days)}</dt><dd>{t('{{from}} to {{to}}', { from, to })}</dd></div>)}</dl>
        </section>
        <MapPlaceholder />
      </div>
      <div className="footer-end">
        <ul aria-label={t('Social media')}>
          {SOCIAL.map(([name, url]) => <li key={name}><a href={url} target="_blank" rel="noreferrer">{name}</a></li>)}
        </ul>
        <p className="quiet"><Trans i18nKey="Posters and film pictures from <a>TMDB</a>. This product uses the TMDB API but is not endorsed or certified by TMDB."
          components={{ a: <a href="https://www.themoviedb.org" target="_blank" rel="noreferrer" /> }} /></p>
      </div>
    </footer>
  )
}

/** A drawing that holds the place of a real map. */
function MapPlaceholder() {
  return (
    <div className="map" role="img" aria-label={t('Map placeholder, not a real map')}>
      <svg viewBox="0 0 320 180" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
        <path className="map-water" d="M0 128c60-8 90 22 150 18s110-30 170-18v52H0z" />
        <path className="map-street" d="M-10 40 330 70M-10 96l340 16M60-10 40 190M130-10l-6 160M205-10l14 170M280-10l-10 160" />
        <path className="map-avenue" d="M-10 150 330 10" />
      </svg>
      <Icon name="pin" />
    </div>
  )
}
