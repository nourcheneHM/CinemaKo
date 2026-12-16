// Before anything is drawn, so that the page never flashes in the wrong colours. The rest is in src/preferences.js.
// A file of its own, because the Content-Security-Policy allows no scripts inside the page.
const theme = localStorage.getItem('theme') ?? 'system'
const isLight = theme === 'system' ? matchMedia('(prefers-color-scheme: light)').matches : theme === 'light'
document.documentElement.dataset.theme = isLight ? 'light' : 'dark'
