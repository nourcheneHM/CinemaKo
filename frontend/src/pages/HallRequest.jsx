import { useState } from 'react'
import { Button, ButtonLink } from '../components/Button.jsx'
import Breadcrumbs from '../components/Breadcrumbs.jsx'
import HireForm from '../components/HireForm.jsx'
import { useFetch } from '../hooks.js'

export default function HallRequest() {
  const halls = useFetch('/halls')
  const [sent, setSent] = useState(false)
  if (sent) {
    return (
      <div className="page narrow">
        <h1 role="status">Request sent</h1>
        <p>Our team will check whether the hall is free and answer by email. You can follow the request, or cancel it, in your member area.</p>
        <div className="actions">
          <ButtonLink className="primary" to="/me/hire">See my requests</ButtonLink>
          <Button onClick={() => setSent(false)}>Request another date</Button>
        </div>
      </div>
    )
  }
  return (
    <div className="page split">
      <title>Private hire | CinemaKo</title>
      <div className="split-intro">
        <Breadcrumbs page="Private hire" />
        <h1 className="display">The whole hall, just for you</h1>
        <p>For birthdays, premieres or talks. Tell us when, and how many people are coming. We check the hall and answer by email.</p>
        <dl className="hall-facts">
          {halls.data?.map((hall) => <div key={hall.id}><dt>{hall.name}</dt><dd><strong className="display">{hall.capacity}</strong> seats</dd></div>)}
        </dl>
      </div>
      <div className="panel">
        <HireForm onSent={() => setSent(true)} />
      </div>
    </div>
  )
}
