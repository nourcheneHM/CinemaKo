# CinemaKo

[![CI](https://github.com/nourcheneHM/CinemaKo/actions/workflows/ci.yml/badge.svg)](https://github.com/nourcheneHM/CinemaKo/actions/workflows/ci.yml)

A cinema website: browse films, choose seats on a map or in a 3D hall, pay, and get a QR ticket. Customers have their own area, and staff have an admin area to run the cinema.

Built with Java 25 and Spring Boot 4.1, React with Vite and React Three Fiber, and PostgreSQL 17.

![A 20-second tour: trailers, the view from a seat, the 3D hall, a foil ticket, the calendar, Arabic, a phone and the analytics](demo/cinemako.gif)


https://github.com/user-attachments/assets/abed7ab0-95bf-4dda-a019-e129a8a3f731


## Features

**Booking**

- Films with trailers, showtimes and events
- Seat picker in 2D (works with the keyboard) and 3D, with the view from your own seat. Pointing at a seat shows its view at once.
- Seats that others take change live, and you see how many people are looking at the same showing
- Films by mood: date night, family, thrill, laugh or cry
- Seats are held for 10 minutes, and for about 30 once payment starts. Two people can never get the same seat.
- Snacks and combos, picked up with a code
- Payment with Stripe Checkout in test mode
- Promo codes, and gift cards that are sent by email. What is left on a card stays there for next time.
- QR ticket, PDF invoice and calendar file, and a foil souvenir ticket in the film's colours to save as a picture
- Waitlist when a showing is sold out
- Private hire of a hall

**Member area**

- My week: a calendar with everything that is booked, and up to three showings for your free evenings
- A private link that keeps your phone's calendar app up to date
- Tickets, watchlist, and a diary of films seen with a recap of the year
- Loyalty points, badges and member levels
- Reviews of films you have seen
- Emails for every step, with reminders 24 hours and 2 hours before a booking

**Admin area**

- Dashboard, analytics with a heat map of the seats, and a weekly schedule per hall
- Films, showtimes, events, snacks, reviews and hall requests
- Promo codes with an end date and a usage limit
- Ticket check with the QR code, and snack pickup. Staff accounts can do only this.

**Everywhere**

- French, English and Arabic (right to left)
- Light and dark theme
- Made for phones too: it can be installed like an app, and tickets open without a connection

## Video tour

Watch the [highlights](demo/cinemako-highlights.mp4) (about 2 minutes) or the [full tour](demo/cinemako-full.mp4) (12 minutes and 23 seconds). Both have captions but no sound. The times below are for the full tour.

| Time | Chapter | What you see |
| --- | --- | --- |
| 0:00 | The public site | Intro 0:02, trailers 0:06, posters by day 0:38, search 0:54, moods 1:04, film page with reviews 1:19, events 1:30, private hire 1:39, questions 1:56, footer 2:03, 404 page 2:08 |
| 2:11 | Your account | Register 2:14, show the password 2:26, confirm the email 2:33, forgotten password 2:44, profile and security 3:16, log out 3:37 |
| 3:44 | Booking a seat | View from a seat 3:47, live seats 3:59, best available 4:10, couple and wheelchair seats 4:15, 3D hall 4:24, snacks and a free one 4:58, promo code and gift card 5:13, Stripe 5:26, foil ticket 5:42, email with invoice and calendar file 5:52, waitlist 6:05 |
| 6:11 | The member area | My week 6:14, month view 6:24, "You're free" 6:31, calendar link 6:36, tickets 6:43, watchlist 6:51, films seen and the year 7:03, rewards 7:15, private hires 7:24, reminder email 7:29 |
| 7:35 | Languages and themes | French 7:37, English 7:44, Arabic 7:48, light and dark 7:55 |
| 8:27 | On a phone | Drawer 8:38, tab bar 8:44, seats 8:49, installing the app 8:58, ticket without a connection 9:02 |
| 9:10 | Running the cinema | Dashboard 9:13, films 9:19, showtimes 9:49, events 10:08, schedule 10:18, hall requests 10:37, reviews 10:52, promo codes 10:59, staff 11:17, analytics 11:29 |
| 11:49 | At the door | Ticket scan 11:54, second scan refused 11:59, snack pickup 12:03, other pages refused 12:15 |

## Screenshots

![Home page](docs/screenshots/home.jpg)

| Seats in 2D | Seats in 3D |
| --- | --- |
| ![Seat map](docs/screenshots/seats-2d.jpg) | ![3D hall](docs/screenshots/seats-3d.jpg) |
| **The view from your seat** | **My week** |
| ![View from seat F7](docs/screenshots/seat-view.jpg) | ![Calendar of the week](docs/screenshots/week.jpg) |
| **Points and badges** | **Arabic, light theme** |
| ![Rewards page](docs/screenshots/rewards.jpg) | ![Film list in Arabic](docs/screenshots/arabic-light.jpg) |
| **Admin: schedule** | **Admin: analytics** |
| ![Weekly schedule of a hall](docs/screenshots/admin-schedule.jpg) | ![Revenue per film](docs/screenshots/admin-analytics.jpg) |

<img src="docs/screenshots/phone-tickets.jpg" width="280" alt="Tickets on a phone, in French">

## Setup

These steps are for Windows. You need:

- [Docker Desktop](https://www.docker.com/products/docker-desktop/)
- Java 25 and Node.js 24 or newer
- The [Stripe CLI](https://docs.stripe.com/stripe-cli) and a free Stripe account

1. Copy the settings file:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Connect the Stripe CLI to your account, and print the webhook secret:

   ```powershell
   stripe login
   stripe listen --print-secret
   ```

3. Fill in `.env`. Each line has a comment. You need at least:

   | Variable | Value |
   | --- | --- |
   | `DB_PASSWORD` | any password |
   | `JWT_SECRET` | at least 32 random characters |
   | `ADMIN_PASSWORD` | at least 12 characters |
   | `DEMO_PASSWORD` | at least 10 characters |
   | `STRIPE_SECRET_KEY` | your test key, `sk_test_...`. Live keys are refused. |
   | `STRIPE_WEBHOOK_SECRET` | the `whsec_...` from step 2 |

   `TMDB_API_KEY` is optional. Without it, films show a picture from their trailer instead of a poster.

4. Start everything, with demo data:

   ```powershell
   powershell -ExecutionPolicy Bypass -File .\start.ps1 -Seed
   ```

   This starts Docker, then opens a window each for the backend, the Stripe webhooks and the frontend. The first start takes longer, because it downloads the dependencies.

5. Open <http://localhost:5173>. Every email the site sends arrives at <http://localhost:8025>.

Later, leave out `-Seed` to start without adding data. Run it with `-Seed` again whenever the programme needs filling up: it covers the three weeks from today and adds only what is missing.

To pay, use the Stripe test card `4242 4242 4242 4242` with any future date and any CVC. Prices are shown in dinars, but the Stripe page charges the same number in euros.

## Demo accounts

`start.ps1 -Seed` adds these. All passwords come from your own `.env`.

| Account | Email | Password |
| --- | --- | --- |
| Admin | `admin@cinema.local` | `ADMIN_PASSWORD` |
| Staff, can only scan tickets and hand out snacks | `staff@cinema.local` | `DEMO_PASSWORD` |
| Customer | `demo@cinema.local` | `DEMO_PASSWORD` |
| 30 more customers | `<name>@public.local`, see below | `DEMO_PASSWORD` |

The admin password is only read when the database is first created. The demo customer has tickets for the coming days (one with snacks), films seen and rated, a watchlist, over 100 points, four badges, the Silver level, an approved and a pending hall request, and a place on a waitlist.

<details>
<summary>The 30 customers</summary>

Each is followed by `@public.local`: `amira.trabelsi`, `youssef.ben.amor`, `salma.jaziri`, `mehdi.chaouachi`, `ines.gharbi`, `karim.mansouri`, `nour.hammami`, `walid.bouazizi`, `rania.khelifi`, `aymen.saidi`, `yasmine.ayari`, `omar.dridi`, `hela.mejri`, `bilel.riahi`, `farah.ben.youssef`, `anis.jebali`, `mariem.sassi`, `hatem.zouari`, `dorra.chebbi`, `seif.tlili`, `emna.kallel`, `ramzi.louati`, `chaima.ferjani`, `nizar.ghannouchi`, `olfa.maalej`, `camille.laurent`, `hugo.moreau`, `emma.wilson`, `luca.romano`, `sofia.marin`.

</details>

| Code | What it does |
| --- | --- |
| `CINEMAKO10` | 10% off, 500 uses |
| `FAMILLE5` | 5 dinars off |
| `ETUDIANT20` | 20% off, for 60 days after the first seed, 200 uses |
| `RENTREE15` | Has expired, to see the message |
| `GIFT-DEMO-CINE-2026` | A gift card with 100 dinars |

Type a code at checkout. One promo code and one gift card work together.

The seed also adds 17 films, 60 days of past bookings, three weeks of showings and events, reviews (three are hidden), hall requests, one sold-out showing with a waitlist and one with only a few seats left.

It is for local use only, because the accounts share one password. It refuses to run when `FRONTEND_URL` starts with `https://`.

New accounts have to confirm their email before they can book: open the link in <http://localhost:8025>. To make someone else staff, log in as the admin and open **People**.

## On a phone, and offline

Installing and offline tickets need the built site, not the development server:

```powershell
cd frontend; npm run build; npm run preview
```

It uses the same address as the development server, so stop that one first. Open the site, then **Tickets** once: from then on they also open without a connection. Browsers allow this only on `https://` addresses and on `localhost`, so a phone needs a copy of the site with HTTPS. Tickets are saved only on phones, tablets and in the installed app, and logging out removes them.

The calendar link is the same: Google Calendar can read it only when the site has a public address.

## Starting the parts yourself

```powershell
docker compose up -d --wait
cd backend; .\mvnw.cmd spring-boot:run
cd frontend; npm install; npm run dev
stripe listen --events checkout.session.completed,checkout.session.expired,payment_intent.payment_failed --forward-to localhost:8080/api/stripe/webhook
```

Use a separate window for each, starting in the project folder.

## Tests

```powershell
cd backend; .\mvnw.cmd test        # the database must be running
cd frontend; npm run lint; npm test; npm run build
```

GitHub runs all of these on every push to `master` and on every pull request.

## Security

- Two people can't book the same seat, because the database refuses it.
- Prices are worked out on the server, and only Stripe's signed message marks a card payment as paid.
- Booking needs a confirmed email address. Logins are limited to 10 tries a minute, per address and per account, and requests to 256 KB.
- A Content-Security-Policy limits what the pages can load. `npm run dev` and `npm run preview` send it. **Another web server has to send it too**, with every page:

  ```
  Content-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' blob: data: https:; font-src 'self' data:; connect-src 'self'; frame-src https://www.youtube-nocookie.com; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'
  ```

  If the API has another address (`VITE_API_URL`), add it to `connect-src`, once with `https://` and once with `wss://`.

## Credits

Posters and backdrops come from [TMDB](https://www.themoviedb.org). This product uses the TMDB API but is not endorsed or certified by TMDB.
