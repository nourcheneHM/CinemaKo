/** A labelled form control. type can be any input type, 'textarea', or with options [[value, text]] 'select' or 'checks' (any number of them). */
export default function Field({ label, hint, type = 'text', options, ...props }) {
  if (type === 'checks') {
    const { name, defaultValue = [] } = props
    return (
      <fieldset className="field checks">
        <legend>{label}</legend>
        {options.map(([value, text]) => <label key={value}><input type="checkbox" name={name} value={value} defaultChecked={defaultValue.includes(value)} /> {text}</label>)}
        {hint && <small>{hint}</small>}
      </fieldset>
    )
  }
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
