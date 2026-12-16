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
          <h2 id="member" className="display">{tier} member</h2>
          <p className="member-points"><strong className="display">{points}</strong> {points === 1 ? 'point' : 'points'}</p>
          <p>{profile.data?.name ?? 'CinemaKo member'}<br />No. {memberNumber}</p>
          <BadgeRow seen={diary.data} />
        </div>
        <div className="member-text">
          <p>You get 1 point for every dinar you pay. {freeSnackPoints} points buy a free snack, which you choose while you book.</p>
          <progress max={freeSnackPoints} value={Math.min(points, freeSnackPoints)} aria-label="Points towards a free snack" />
          <p className="quiet">
            {points >= freeSnackPoints ? 'You have enough for a free snack.' : `${freeSnackPoints - points} more to your next free snack.`}
          </p>
          <p>{next ? `See ${next.left} more ${next.left === 1 ? 'film' : 'films'} with us to become a ${next.name} member.` : 'Gold is as high as it goes. Thank you for coming so often.'}</p>
        </div>
      </section>
      <section aria-labelledby="badges">
        <h2 id="badges">Badges</h2>
        <BadgeGuide seen={diary.data} />
      </section>
    </>
  )
}
