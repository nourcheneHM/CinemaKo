import { t } from 'i18next'
const VALUES = [1, 2, 3, 4, 5]
const Star = ({ on }) => <span className={on ? 'star is-on' : 'star'} aria-hidden="true">★</span>

export function Stars({ value }) {
  return <span className="stars" role="img" aria-label={t('{{value}} out of 5 stars', { value })}>{VALUES.map((n) => <Star key={n} on={n <= value} />)}</span>
}

/** name must be unique on the page. value is 1 to 5, or 0 or null for none yet. */
export default function StarInput({ legend, name, value, onChange }) {
  return (
    <fieldset className="star-input">
      <legend className="sr-only">{legend}</legend>
      {VALUES.map((n) => (
        <label key={n}>
          <input type="radio" name={name} value={n} required checked={value === n} onChange={() => onChange(n)} />
          <Star on={n <= value} /><span className="sr-only">{t('{{count}} stars', { count: n })}</span>
        </label>
      ))}
    </fieldset>
  )
}
