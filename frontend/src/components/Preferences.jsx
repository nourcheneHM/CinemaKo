import i18next, { t } from 'i18next'
import { LANGUAGES } from '../i18n.js'
import { changePreferences, useTheme } from '../preferences.js'
import { Button } from './Button.jsx'
import Icon from './Icon.jsx'

/** The language and light or dark. Settings also has "same as the device". */
export default function Preferences() {
  const [, shown] = useTheme()
  const isLight = shown === 'light'
  return (
    <div className="preferences">
      {/* Every language by its own name, so that people find theirs */}
      <select aria-label={t('Language')} value={i18next.language} onChange={(event) => changePreferences({ language: event.target.value })}>
        {LANGUAGES.map(([code, name]) => <option key={code} value={code} lang={code}>{name}</option>)}
      </select>
      <Button className="round plain" aria-label={isLight ? t('Switch to dark colours') : t('Switch to light colours')}
        onClick={() => changePreferences({ theme: isLight ? 'dark' : 'light' })}><Icon name={isLight ? 'moon' : 'sun'} /></Button>
    </div>
  )
}
