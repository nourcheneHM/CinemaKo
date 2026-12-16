import i18next from 'i18next'
import { initReactI18next } from 'react-i18next'

// The English text is the key, so the code stays readable and English needs a file only for its plurals.
// Plurals are separate keys: _one in French and English; _one, _two, _few and _many in Arabic. The rest is the plain key.
const FILES = {
  fr: () => import('./locales/fr.json', { with: { type: 'json' } }),
  en: () => import('./locales/en.json', { with: { type: 'json' } }),
  ar: () => import('./locales/ar.json', { with: { type: 'json' } }),
}
export const LANGUAGES = [['fr', 'Français'], ['en', 'English'], ['ar', 'العربية']]

/** Loads a language if needed and switches to it. Anything unknown becomes French. */
export async function loadLanguage(wanted) {
  const language = Object.hasOwn(FILES, wanted) ? wanted : 'fr'
  if (!i18next.isInitialized) {
    await i18next.use(initReactI18next).init({
      lng: language, resources: {}, fallbackLng: false, keySeparator: false, nsSeparator: false,
      interpolation: { escapeValue: false }, // React does that
    })
  }
  if (!i18next.hasResourceBundle(language, 'translation')) {
    i18next.addResourceBundle(language, 'translation', (await FILES[language]()).default)
  }
  await i18next.changeLanguage(language)
  return language
}

/** Marks a text in a constant. It is translated later, with t(), where it is shown; the test finds it by this name. */
export const mark = (text) => text

/** Genres, descriptions and snacks the cinema started with are translated. What an admin typed is shown as it is. */
export const stored = (text) => (i18next.exists(text) ? i18next.t(text) : text)

/** 1, or -1 in Arabic: for everything that moves forwards or backwards. */
export const forward = () => (i18next.dir() === 'rtl' ? -1 : 1)

/** Between two things that are shown after each other. */
export const comma = () => (forward() < 0 ? '، ' : ', ')
