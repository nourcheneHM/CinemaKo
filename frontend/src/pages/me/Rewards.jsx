import { t } from 'i18next'
import { Trans } from 'react-i18next'
import { Link } from 'react-router'
import { BadgeGuide, BadgeRow } from '../../components/Badges.jsx'
import Status, { Skeleton } from '../../components/Status.jsx'
import { tierOf } from '../../diary.js'

export default function Rewards({ profile, loyalty, diary }) {
  if (!loyalty.data) return <Status of={loyalty}><Skeleton className="skeleton-card" /></Status>
  if (!diary.data) return <Status of={diary}><Skeleton className="skeleton-card" /></Status>
  const { memberNumber, points, freeSnackPoints } = loyalty.data
  const { name: tier, next } = tierOf(diary.data.length)
  return (
    <>
      <section className={`member ${tier}`} aria-labelledby="member">
        <div className="member-card">
          <h2 id="member" className="display">{t('{{tier}} member', { tier: t(tier) })}</h2>
          <p className="member-points"><Trans i18nKey="<b>{{count}}</b> points" count={points} components={{ b: <strong className="display" /> }} /></p>
          <p>{profile.data?.name ?? t('CinemaKo member')}<br />{t('No. {{number}}', { number: memberNumber })}</p>
          <BadgeRow seen={diary.data} />
        </div>
        <div className="member-text">
          <p>{t('You get 1 point for every dinar you pay. {{count}} points buy a free snack, which you choose while you book.', { count: freeSnackPoints })}</p>
          <progress max={freeSnackPoints} value={Math.min(points, freeSnackPoints)} aria-label={t('Points towards a free snack')} />
          <p className="quiet">
            {points >= freeSnackPoints ? t('You have enough for a free snack.') : t('{{count}} more points to your next free snack.', { count: freeSnackPoints - points })}
          </p>
          <p>{next ? t('See {{count}} more films with us to become a {{tier}} member.', { count: next.left, tier: t(next.name) }) : t('Gold is as high as it goes. Thank you for coming so often.')}</p>
        </div>
      </section>
      <section aria-labelledby="badges">
        <h2 id="badges">{t('Badges')}</h2>
        <BadgeGuide seen={diary.data} />
      </section>
      <section aria-labelledby="gifts">
        <h2 id="gifts">{t('Gift cards')}</h2>
        <p>{t('Got a code? Type it when you pay for your seats.')} <Link to="/gift-cards">{t('Buy a gift card')}</Link></p>
      </section>
    </>
  )
}
