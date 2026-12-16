import assert from 'node:assert/strict'
import fs from 'node:fs'
import { test } from 'node:test'
import ar from './locales/ar.js'
import en from './locales/en.js'
import fr from './locales/fr.js'

const read = (folder, ending) => fs.readdirSync(folder, { recursive: true }).map(String)
  .filter((name) => name.endsWith(ending) && !name.includes('.test.')).map((name) => fs.readFileSync(`${folder}/${name}`, 'utf8'))
const found = (files, pattern) => files.flatMap((file) => [...file.matchAll(pattern)].map((match) => match[1].replaceAll("\\'", "'")))

const website = [...read('src', '.js'), ...read('src', '.jsx')]
const texts = new Set([
  ...found(website, /\b(?:t|mark)\('((?:[^'\\]|\\.)+)'/g),
  ...found(website, /i18nKey="([^"]+)"/g),
])
// The messages of the server: whole sentences, or the start of one that has a number in it
const backend = read('../backend/src/main/java', '.java')
const errors = backend.flatMap((file) => [...file.matchAll(/(?:new ResponseStatusException|reject|forStatusAndDetail)\(([^;]*);/g)])
  .flatMap(([, rest]) => [...rest.matchAll(/(\+\s*)?"([A-Z][^"]+ [^"]*)"/g)]).map((match) => match[2])
  .filter((text) => text !== 'Invalid signature') // only Stripe sees it

const marks = (text) => [...new Set(text.match(/\{\{\w+\}\}|<\/?\w+>/g))].sort()

test('every text of the website is in French and Arabic, in every plural form', () => {
  assert.ok(texts.size > 500, `only ${texts.size} texts found`)
  const missing = []
  for (const text of texts) {
    const counts = text.includes('{{count}}')
    for (const [language, file, forms] of [['fr', fr, ['_one']], ['ar', ar, ['_one', '_two', '_few', '_many']], ['en', en, ['_one']]]) {
      for (const form of ['', ...(counts ? forms : [])]) {
        if (!file[text + form] && !(language === 'en' && !form)) missing.push(`${language}: ${text}${form}`)
      }
    }
  }
  assert.deepEqual(missing, [])
})

test('so is every error message of the server', () => {
  assert.ok(errors.length > 40, `only ${errors.length} messages found`)
  for (const file of [fr, ar]) {
    assert.deepEqual(errors.filter((text) => !Object.keys(file).some((key) => (text.endsWith(' ') ? key.startsWith(text) : key === text))), [])
  }
})

test('so are the films of the demo seed', () => {
  const films = fs.readFileSync('../backend/src/main/java/com/cinema/demo/DemoFilms.java', 'utf8')
  const shown = [...films.matchAll(/new Film\("[^"]+", "([^"]+)", "([^"]+)"/g)].flatMap((film) => film.slice(1))
  assert.ok(shown.length > 30, `only ${shown.length} texts found`)
  for (const file of [fr, ar]) assert.deepEqual(shown.filter((text) => !file[text]), [])
})

test('translations keep the values and links of the English text', () => {
  for (const file of [fr, ar]) {
    for (const [key, text] of Object.entries(file)) {
      const [, english, form] = key.match(/^(.*?)(_one|_two|_few|_many)?$/s)
      const expected = marks(english).filter((mark) => !(form && mark === '{{count}}' && !text.includes(mark)))
      assert.deepEqual(marks(text), expected, key)
    }
  }
})
