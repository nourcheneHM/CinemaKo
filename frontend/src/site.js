import { mark } from './i18n.js'

// Placeholders: replace them with the cinema's real details before the site goes online
export const CONTACT = { phone: '+216 00 000 000', email: 'hello@cinemako.example', address: ['1 Example Street', '1000 Tunis'] }
export const HOURS = [[mark('Monday to Friday'), '13:00', '23:30'], [mark('Saturday and Sunday'), '11:00', '00:30']]
export const SOCIAL = [['Instagram', 'https://www.instagram.com/'], ['Facebook', 'https://www.facebook.com/'], ['YouTube', 'https://www.youtube.com/']]
export const DIRECTIONS_URL = `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(CONTACT.address.join(', '))}`
