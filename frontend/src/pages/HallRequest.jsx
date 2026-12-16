import { t } from 'i18next'
import { useState } from 'react'
import { Trans } from 'react-i18next'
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
        <h1 role="status">{t('Request sent')}</h1>
        <p>{t('Our team will check whether the hall is free and answer by email. You can follow the request, or cancel it, in your member area.')}</p>
        <div className="actions">
          <ButtonLink className="primary" to="/me/hire">{t('See my requests')}</ButtonLink>
          <Button onClick={() => setSent(false)}>{t('Request another date')}</Button>
        </div>
      </div>
    )
  }
  return (
    <div className="page split">
      <title>{`${t('Private hire')} | CinemaKo`}</title>
      <div className="split-intro">
        <Breadcrumbs page={t('Private hire')} />
        <h1 className="display">{t('The whole hall, just for you')}</h1>
        <p>{t('For birthdays, premieres or talks. Tell us when, and how many people are coming. We check the hall and answer by email.')}</p>
        <dl className="hall-facts">
          {halls.data?.map((hall) => <div key={hall.id}><dt>{hall.name}</dt><dd><Trans i18nKey="<b>{{count}}</b> seats" count={hall.capacity} components={{ b: <strong className="display" /> }} /></dd></div>)}
        </dl>
      </div>
      <div className="panel">
        <HireForm onSent={() => setSent(true)} />
      </div>
    </div>
  )
}
