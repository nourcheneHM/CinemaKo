import { useState } from 'react'
import { api } from '../api.js'
import { formatDate } from '../format.js'
import { useAction, useFetch, useUser } from '../hooks.js'
import { toast } from '../toast.js'
import { Button } from './Button.jsx'
import Field from './Field.jsx'
import Status, { Skeleton } from './Status.jsx'

const VALUES = [1, 2, 3, 4, 5]
const Star = ({ on }) => <span className={on ? 'star is-on' : 'star'} aria-hidden="true">★</span>

export function Stars({ value }) {
  return <span className="stars" role="img" aria-label={`${value} out of 5 stars`}>{VALUES.map((n) => <Star key={n} on={n <= value} />)}</span>
}

/** reviews is the useFetch result for this film, which the page also needs for the average. */
export default function Reviews({ movieId, reviews }) {
  const mine = useFetch(useUser() ? `/me/movies/${movieId}/review` : null)
  const own = mine.data?.review
  return (
    <section className="reviews" aria-labelledby="reviews">
      <h2 id="reviews">Reviews</h2>
      <Status of={reviews}><Skeleton className="skeleton-row" lines={2} /></Status>
      {reviews.data?.count === 0 && <p className="quiet">No reviews yet. Anyone who saw the film here can write one.</p>}
      {mine.data?.allowed && !own && <ReviewForm movieId={movieId} onSaved={() => { reviews.reload(); mine.reload() }} />}
      {own?.hidden && <p className="notice">Our team has hidden your review, so only you know about it.</p>}
      <ul>
        {reviews.data?.reviews.map((review) => (
          <li key={review.id}>
            <p><Stars value={review.stars} /> <strong>{review.id === own?.id ? 'You' : review.author ?? 'A guest'}</strong> <span className="quiet">{formatDate(review.createdAt)}</span></p>
            <p className="review-text">{review.text}</p>
          </li>
        ))}
      </ul>
    </section>
  )
}

function ReviewForm({ movieId, onSaved }) {
  const [stars, setStars] = useState(0)
  const send = useAction(async (text) => {
    await api(`/movies/${movieId}/reviews`, { method: 'POST', body: { stars, text } })
    toast('Thanks, your review is published.')
    onSaved()
  })
  return (
    <form className="panel" onSubmit={(event) => { event.preventDefault(); send.run(event.target.text.value) }}>
      <h3>You saw this film. How was it?</h3>
      <fieldset className="star-input">
        <legend className="sr-only">Stars</legend>
        {VALUES.map((n) => (
          <label key={n}>
            <input type="radio" name="stars" value={n} required checked={stars === n} onChange={() => setStars(n)} />
            <Star on={n <= stars} /><span className="sr-only">{n === 1 ? '1 star' : `${n} stars`}</span>
          </label>
        ))}
      </fieldset>
      <Field label="Your review" name="text" type="textarea" maxLength={2000} required hint="Shown with your first name. You can’t change it afterwards." />
      {send.error && <p className="notice error" role="alert">{send.error}</p>}
      <Button type="submit" className="primary" disabled={send.busy}>Publish review</Button>
    </form>
  )
}
