/** A labelled form control. type can be any input type, 'textarea' or 'select' (with options [[value, text]]). */
export default function Field({ label, hint, type = 'text', options, ...props }) {
  let control = <input type={type} {...props} />
  if (type === 'textarea') control = <textarea rows={4} {...props} />
  if (type === 'select') {
    control = <select {...props}>{options.map(([value, text]) => <option key={value} value={value}>{text}</option>)}</select>
  }
  return (
    <label className="field">
      <span>{label}</span>
      {control}
      {hint && <small>{hint}</small>}
    </label>
  )
}
