import { useEffect } from 'react'
import { Link, useLocation } from 'react-router'
import { Poster } from '../components/Artwork.jsx'
import { ButtonLink } from '../components/Button.jsx'
import Hero from '../components/Hero.jsx'
import { NowShowing } from '../components/Programme.jsx'
import QuickBook from '../components/QuickBook.jsx'
import SeatIcon from '../components/SeatIcon.jsx'
import Status, { Skeleton } from '../components/Status.jsx'
import { formatShort } from '../format.js'
import { useFetch, useProgramme } from '../hooks.js'
import { MAX_SEATS } from '../seats.js'
import { CONTACT } from '../site.js'

const QUESTIONS = [
  ['How long are my seats kept?', 'Ten minutes from when you hold them. When you go on to the payment page you get about thirty minutes, so there is time to find your card.'],
  ['Do I need to print my ticket?', 'No. Show the QR code on your phone at the door. One code covers everyone on the booking, so arrive together. You’ll find it in your email and under My bookings.'],
  ['Can I see the view before I book?', 'Yes. Open the 3D hall while you choose, then press “View from your seat”.'],
  ['How many seats can I book?', `Up to ${MAX_SEATS} for one showing. Couple seats come in pairs.`],
  ['Where are the wheelchair spaces?', 'In the front row of both halls. They are blue on the seat map and cost the same as a standard seat.'],
  ['Can I cancel or change a booking?', <>Not online. Write to <a href={`mailto:${CONTACT.email}`}>{CONTACT.email}</a> with your booking number and we’ll see what we can do.</>],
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
      <title>CinemaKo | See the view before you book</title>
      <h1 className="sr-only">CinemaKo, films, events and private hire</h1>
      {!programme.data && !programme.error && <Skeleton className="skeleton-hero" />}
      {nowShowing.length > 0 && <Hero films={nowShowing} />}
      <div className="page home">
        <HowItWorks films={nowShowing} />
        <NowShowing programme={programme}><p className="after-rail"><Link to="/movies">All movies, and what’s coming soon</Link></p></NowShowing>
        <section className="home-events" aria-labelledby="upcoming-events">
          <div>
            <h2 id="upcoming-events">Events</h2>
            <p className="quiet">Special nights, talks and marathons.</p>
            <ButtonLink to="/events">See all events</ButtonLink>
          </div>
          <div>
            <Status of={events} />
            {events.data?.length === 0 && <p>Nothing planned right now.</p>}
            <ul className="event-lines">
              {events.data?.slice(0, 3).map((event) => (
                <li key={event.id}><strong>{event.title}</strong> <span className="quiet">{formatShort(event.startsAt)}</span></li>
              ))}
            </ul>
          </div>
        </section>
        <section className="hire-band" aria-labelledby="hire">
          <h2 id="hire" className="display">Take the whole hall</h2>
          <p>Birthdays, premieres and talks, on the big screen with your own guest list.</p>
          <ButtonLink to="/private-hire">Hire a hall</ButtonLink>
        </section>
        <section className="faq" aria-labelledby="faq">
          <h2 id="faq">Questions people ask</h2>
          <div>
            {QUESTIONS.map(([question, answer]) => (
              <details key={question} name="faq">
                <summary><h3>{question}</h3></summary>
                <p>{answer}</p>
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
      <h2 id="how">How booking works</h2>
      <ol>
        <li>
          <div className="how-picture how-films" aria-hidden="true">{films.slice(0, 3).map((film) => <Poster key={film.id} movie={film} />)}</div>
          <h3>Pick a film and a time</h3>
          <p>Every showing for the coming days, with its hall and price.</p>
        </li>
        <li>
          <div className="how-picture how-seats" aria-hidden="true">
            {Array.from({ length: 12 }, (_, i) => <SeatIcon key={i} type={i < 6 ? 'STANDARD' : 'VIP'} state={i === 8 || i === 9 ? 'selected' : i === 1 || i === 2 ? 'BOOKED' : 'FREE'} />)}
          </div>
          <h3>Choose your seats</h3>
          <p>Sit in any seat in 3D first. We hold yours for ten minutes while you decide.</p>
        </li>
        <li>
          <div className="how-picture how-ticket" aria-hidden="true"><span className="display">CinemaKo</span><span className="how-code" /></div>
          <h3>Show your code at the door</h3>
          <p>Pay by card and the ticket arrives by email. One code for everyone.</p>
        </li>
      </ol>
      {films.length > 0 && <QuickBook films={films} />}
    </section>
  )
}
