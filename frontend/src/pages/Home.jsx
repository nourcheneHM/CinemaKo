import { t } from 'i18next'
import { useEffect } from 'react'
import { Trans } from 'react-i18next'
import { Link, useLocation } from 'react-router'
import { Poster } from '../components/Artwork.jsx'
import { ButtonLink } from '../components/Button.jsx'
import Hero from '../components/Hero.jsx'
import Intro from '../components/Intro.jsx'
import { NowShowing } from '../components/Programme.jsx'
import Icon from '../components/Icon.jsx'
import QuickBook from '../components/QuickBook.jsx'
import SeatIcon from '../components/SeatIcon.jsx'
import Status, { Empty, Skeleton } from '../components/Status.jsx'
import { formatShort } from '../format.js'
import { useFetch, useProgramme } from '../hooks.js'
import { mark } from '../i18n.js'
import { MAX_SEATS } from '../seats.js'
import { CONTACT } from '../site.js'

const QUESTIONS = [
  [mark('How long are my seats kept?'), mark('Ten minutes from when you hold them. When you go on to the payment page you get about thirty minutes, so there is time to find your card.')],
  [mark('Do I need to print my ticket?'), mark('No. Show the QR code on your phone at the door. One code covers everyone on the booking, so arrive together. You’ll find it in your email and under Tickets.')],
  [mark('Can I see the view before I book?'), mark('Yes. Open the 3D hall while you choose, then press “View from your seat”.')],
  [mark('How many seats can I book?'), mark('Up to {{max}} for one showing. Couple seats come in pairs.')],
  [mark('Where are the wheelchair spaces?'), mark('In the front row of both halls. They are blue on the seat map and cost the same as a standard seat.')],
  [mark('Can I cancel or change a booking?'), mark('Not online. Write to <a>{{email}}</a> with your booking number and we’ll see what we can do.')],
]

export default function Home() {
  const programme = useProgramme()
  const events = useFetch('/events')
  const nowShowing = programme.data?.nowShowing ?? []
  const { hash, key } = useLocation()

  // Links like /#faq, also from other pages. Again once the films are there, because they move the page.
  useEffect(() => {
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView()
  }, [hash, key, programme.data])

  return (
    <>
      <title>{`CinemaKo | ${t('See the view before you book')}`}</title>
      <Intro />
      <h1 className="sr-only">{t('CinemaKo, films, events and private hire')}</h1>
      {!programme.data && !programme.error && <Skeleton className="skeleton-hero" />}
      {nowShowing.length > 0 && <Hero films={nowShowing.slice(0, 6)} />}
      <div className="page home">
        <HowItWorks films={nowShowing} />
        <NowShowing programme={programme}><p className="after-rail"><Link to="/movies">{t('All movies, and what’s coming soon')}</Link></p></NowShowing>
        <section className="home-events" aria-labelledby="upcoming-events">
          <div>
            <h2 id="upcoming-events">{t('Events')}</h2>
            <p className="quiet">{t('Special nights, talks and marathons.')}</p>
            <ButtonLink to="/events">{t('See all events')}</ButtonLink>
          </div>
          <div>
            <Status of={events} />
            {events.data?.length === 0 && <Empty icon="calendar" title={t('Nothing planned right now')}>{t('You could be next: hire a hall for an event of your own.')}</Empty>}
            <ul className="event-lines">
              {events.data?.slice(0, 3).map((event) => (
                <li key={event.id}><strong>{event.title}</strong> <span className="quiet">{formatShort(event.startsAt)}</span></li>
              ))}
            </ul>
          </div>
        </section>
        <section className="hire-band" aria-labelledby="hire">
          <h2 id="hire" className="display">{t('Take the whole hall')}</h2>
          <p>{t('Birthdays, premieres and talks, on the big screen with your own guest list.')}</p>
          <ButtonLink to="/private-hire">{t('Hire a hall')}</ButtonLink>
        </section>
        <section className="faq" aria-labelledby="faq">
          <h2 id="faq">{t('Questions people ask')}</h2>
          <div>
            {QUESTIONS.map(([question, answer]) => (
              <details key={question} name="faq">
                <summary><h3>{t(question)}</h3></summary>
                <p><Trans i18nKey={answer} values={{ max: MAX_SEATS, email: CONTACT.email }} components={{ a: <a href={`mailto:${CONTACT.email}`} /> }} /></p>
              </details>
            ))}
          </div>
        </section>
      </div>
    </>
  )
}

/** The three steps, each with the thing you will actually see, and then the form to start. */
function HowItWorks({ films }) {
  return (
    <section className="how" aria-labelledby="how">
      <h2 id="how">{t('How booking works')}</h2>
      <ol>
        <li>
          <div className="how-picture how-films" aria-hidden="true">{films.length ? films.slice(0, 3).map((film) => <Poster key={film.id} movie={film} />) : <Icon name="film" />}</div>
          <h3>{t('Pick a film and a time')}</h3>
          <p>{t('Every showing for the coming days, with its hall and price.')}</p>
        </li>
        <li>
          <div className="how-picture how-seats" aria-hidden="true">
            {Array.from({ length: 12 }, (_, i) => <SeatIcon key={i} type={i < 6 ? 'STANDARD' : 'VIP'} state={i === 8 || i === 9 ? 'selected' : i === 1 || i === 2 ? 'BOOKED' : 'FREE'} />)}
          </div>
          <h3>{t('Choose your seats')}</h3>
          <p>{t('Sit in any seat in 3D first. We hold yours for ten minutes while you decide.')}</p>
        </li>
        <li>
          <div className="how-picture how-ticket" aria-hidden="true"><span className="display">CinemaKo</span><span className="how-code" /></div>
          <h3>{t('Show your code at the door')}</h3>
          <p>{t('Pay by card and the ticket arrives by email. One code for everyone.')}</p>
        </li>
      </ol>
      {films.length > 0 && <QuickBook films={films} />}
    </section>
  )
}
