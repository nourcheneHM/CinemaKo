import { t } from 'i18next'
import { useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { api } from '../api.js'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import { Button } from '../components/Button.jsx'
import Field from '../components/Field.jsx'
import Status, { Empty } from '../components/Status.jsx'
import { formatDate, price } from '../format.js'
import { useAction, useFetch, useUser } from '../hooks.js'

/** Buying a gift card. The amounts come from the server, which accepts no others. */
export default function GiftCards() {
  const user = useUser()
  const amounts = useFetch('/gift-cards')
  return (
    <div className="page split">
      <title>{`${t('Gift cards')} | CinemaKo`}</title>
      <div className="stack">
        <Breadcrumbs page={t('Gift cards')} />
        <h1>{t('Give an evening at the cinema')}</h1>
        <p>{t('We email the code to whoever you choose. They type it when they pay for their seats; what is left stays on the card, and it never expires.')}</p>
        {user && <Bought />}
      </div>
      <div className="panel">
        <Status of={amounts} />
        {amounts.data && <GiftForm amounts={amounts.data} isLoggedIn={!!user} />}
      </div>
    </div>
  )
}

function GiftForm({ amounts, isLoggedIn }) {
  const [amount, setAmount] = useState(amounts[1])
  const navigate = useNavigate()
  const buy = useAction(async (form) => {
    const { url } = await api('/gift-cards', { method: 'POST', body: { amount, ...Object.fromEntries(new FormData(form)) } })
    window.location.assign(url)
  })
  function submit(event) {
    event.preventDefault()
    if (isLoggedIn) buy.run(event.target)
    else navigate('/login', { state: { from: '/gift-cards' } })
  }
  return (
    <form onSubmit={submit}>
      <div className="amounts" role="group" aria-label={t('Amount')}>
        {amounts.map((value) => <Button key={value} className="mood" aria-pressed={value === amount} onClick={() => setAmount(value)}>{price(value)}</Button>)}
      </div>
      {isLoggedIn && (
        <>
          <Field label={t('Their email')} name="recipientEmail" type="email" autoComplete="off" maxLength={254} required />
          <Field label={t('Message (optional)')} name="message" type="textarea" maxLength={300} />
        </>
      )}
      {buy.error && <p className="notice error" role="alert">{buy.error}</p>}
      <Button type="submit" className="primary" disabled={buy.busy}>{isLoggedIn ? t('Pay by card') : t('Log in to buy one')}</Button>
      <p className="quiet">{t('You’ll pay on Stripe’s secure page. This demo runs in test mode, so that page shows euros and no money is taken.')}</p>
    </form>
  )
}

/** Stripe sends people back with ?bought=, but only its message to the server marks the card as paid, so wait for that. */
function Bought() {
  const [params] = useSearchParams()
  const [waiting, setWaiting] = useState(true)
  const latest = params.get('bought')
  const cards = useFetch('/me/gift-cards', latest && waiting ? 2000 : undefined)
  const card = cards.data?.find(({ id }) => id === Number(latest))
  if (waiting && cards.data && (!card || card.paidAt)) setWaiting(false)
  const paid = cards.data?.filter(({ paidAt }) => paidAt) ?? []
  return (
    <>
      {card && <p className="notice good" role="status">{card.paidAt ? t('Your gift card is on its way to {{email}}.', { email: card.recipientEmail }) : t('Confirming your payment')}</p>}
      <section aria-labelledby="bought">
        <h2 id="bought">{t('Gift cards you bought')}</h2>
        <Status of={cards} />
        {cards.data && paid.length === 0 && <Empty icon="gift" title={t('None yet')}>{t('The ones you buy are listed here.')}</Empty>}
        <ul className="bought">
          {paid.map(({ id, amount, recipientEmail, paidAt }) => <li key={id}><strong>{price(amount)}</strong> <span>{recipientEmail}</span> <span className="quiet">{formatDate(paidAt)}</span></li>)}
        </ul>
      </section>
    </>
  )
}
