import assert from 'node:assert/strict'
import { test } from 'node:test'
import react from '@vitejs/plugin-react'
import { JSDOM } from 'jsdom'
import { runnerImport } from 'vite'
import { loadLanguage } from './i18n.js'

await loadLanguage('en')

const { window } = new JSDOM('<div id="root"></div>')
Object.assign(globalThis, { window, document: window.document, IS_REACT_ACT_ENVIRONMENT: true })
const { act, createElement: h } = await import('react')
const { createRoot } = await import('react-dom/client')
const { module } = await runnerImport('/src/components/PasswordInput.jsx', { configFile: false, plugins: [react()] })

test('the password can be shown and hidden, and is hidden again after sending the form', async () => {
  let sent = 0
  const onSubmit = (event) => { event.preventDefault(); sent++ }
  await act(() => createRoot(document.getElementById('root')).render(h('form', { onSubmit },
    h(module.default, { label: 'Current password', name: 'currentPassword', autoComplete: 'current-password' }), h('button', { type: 'submit' }, 'Send'))))
  const input = document.querySelector('input')
  const [toggle, send] = document.querySelectorAll('button')
  const looks = () => [input.type, toggle.getAttribute('aria-label'), toggle.getAttribute('aria-pressed')]
  const hidden = ['password', 'Show password', 'false']

  assert.deepEqual(looks(), hidden)
  assert.equal(input.getAttribute('autocomplete'), 'current-password')
  assert.equal(input.labels[0].textContent, 'Current password')
  assert.equal(toggle.tabIndex, 0)

  input.value = 'velvet curtain'
  await act(() => toggle.click())
  assert.deepEqual(looks(), ['text', 'Hide password', 'true'])
  assert.equal(input.value, 'velvet curtain')
  await act(() => toggle.click())
  assert.deepEqual(looks(), hidden)
  assert.equal(sent, 0)

  await act(() => toggle.click())
  await act(() => send.click())
  assert.equal(sent, 1)
  assert.deepEqual(looks(), hidden)
})
