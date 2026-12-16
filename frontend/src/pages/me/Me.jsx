import { t } from 'i18next'
import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import BookingList from '../../components/BookingList.jsx'
import { ButtonLink } from '../../components/Button.jsx'
import Calendar from '../../components/Calendar.jsx'
import Diary from '../../components/Diary.jsx'
import HireList from '../../components/HireList.jsx'
import SideLayout from '../../components/SideLayout.jsx'
import { Empty } from '../../components/Status.jsx'
import TabBar, { BackToTop } from '../../components/TabBar.jsx'
import { initials, ticketsThisWeek, tierOf } from '../../diary.js'
import { useFetch } from '../../hooks.js'
import { comma, mark } from '../../i18n.js'
import { MEMBER_LINKS } from '../../member.js'
import { saveTickets } from '../../offline.js'
import Rewards from './Rewards.jsx'
import Settings from './Settings.jsx'
import Watchlist from './Watchlist.jsx'

const PAGES = { week: Calendar, tickets: BookingList, watchlist: Watchlist, films: Diary, rewards: Rewards, hire: HireList, settings: Settings }

/** The member area. What the sidebar needs is loaded once here and shared with the pages, so both always agree. */
export default function Me() {
  const { section } = useParams()
  const [now] = useState(() => new Date())
  const member = {
    profile: useFetch('/me'),
    loyalty: useFetch('/me/loyalty'),
    diary: useFetch('/me/diary'),
    bookings: useFetch('/me/bookings'),
    requests: useFetch('/me/hall-requests'),
  }
  const bookings = member.bookings.data
  useEffect(() => { if (bookings) saveTickets(bookings).catch(() => {}) }, [bookings])
  const name = t(MEMBER_LINKS.find(([key]) => key === section)?.[1] ?? mark('Not found'))
  const Page = Object.hasOwn(PAGES, section) ? PAGES[section] : null
  const badges = {
    tickets: [ticketsThisWeek(bookings ?? [], now), t('this week')],
    hire: [member.requests.data?.filter((request) => request.status === 'PENDING').length, t('waiting for an answer')],
  }
  return (
    <div className="site has-tab-bar">
      <title>{`${name} | CinemaKo`}</title>
      <SideLayout base="/me" label={t('Member area')} className="member-main" links={MEMBER_LINKS} badges={badges} section={section}
        top={<MemberTop {...member} />} trail={[[mark('Me'), '/me']]} page={name}>
        {Page ? <><h1>{name}</h1><Page {...member} /></> : (
          <Empty icon="search" title={t('This page doesn’t exist')} action={<ButtonLink className="primary" to="/me/week">{t('Go to my week')}</ButtonLink>} />
        )}
      </SideLayout>
      <BackToTop />
      <TabBar />
    </div>
  )
}

/** Who is logged in, with a link to what that earns. */
function MemberTop({ profile, loyalty, diary }) {
  const tier = tierOf(diary.data?.length ?? 0).name
  const points = loyalty.data?.points
  return (
    <Link className={`member-top ${tier}`} to="/me/rewards" title={t('Your rewards')}>
      <span className="avatar" aria-hidden="true">{profile.data && initials(profile.data)}</span>
      <span className="member-name">
        <strong>{profile.data?.name ?? profile.data?.email ?? t('Your account')}</strong>
        {diary.data && points !== undefined && <small>{t(tier)}{comma()}{t('{{count}} points', { count: points })}</small>}
      </span>
    </Link>
  )
}
