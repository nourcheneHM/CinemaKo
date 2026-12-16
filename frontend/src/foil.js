import { t } from 'i18next'
import { formatDay, formatTime } from './format.js'

const WIDTH = 1200
const HEIGHT = 600
const PICTURE = 400 // the poster, and where the ticket would be torn
const CREAM = '#f8f0e4'
const HOUSE_COLOURS = [{ h: 355, s: 80 }, { h: 40, s: 74 }] // red and gold, for pictures without colours

/** [r, g, b] to {h, s, l} in degrees and percent. */
function toHsl(r, g, b) {
  const max = Math.max(r, g, b) / 255
  const min = Math.min(r, g, b) / 255
  const range = max - min
  const l = (max + min) / 2
  if (!range) return { h: 0, s: 0, l: l * 100 }
  const [red, green, blue] = [r / 255, g / 255, b / 255]
  const h = max === red ? (green - blue) / range : max === green ? (blue - red) / range + 2 : (red - green) / range + 4
  return { h: (h * 60 + 360) % 360, s: (range / (1 - Math.abs(2 * l - 1))) * 100, l: l * 100 }
}

/**
 * The two strongest colours in a picture's pixels (r, g, b, a, r, g, …), as {h, s}. The second is clearly different from
 * the first. Black, white and grey don't count: every poster is full of them.
 */
export function dominantColours(pixels) {
  const groups = Array.from({ length: 24 }, () => ({ weight: 0, x: 0, y: 0, s: 0 }))
  for (let i = 0; i < pixels.length; i += 4) {
    const { h, s, l } = toHsl(pixels[i], pixels[i + 1], pixels[i + 2])
    if (s < 20 || l < 10 || l > 92) continue
    const weight = s * (1 - Math.abs(l / 50 - 1))
    const group = groups[Math.floor(h / 15)]
    const angle = (h / 180) * Math.PI
    group.weight += weight
    group.x += Math.cos(angle) * weight // hues are a circle: the middle of 350 and 10 is 0
    group.y += Math.sin(angle) * weight
    group.s += s * weight
  }
  const colours = groups.filter((group) => group.weight > 0).sort((a, b) => b.weight - a.weight)
    .map(({ weight, x, y, s }) => ({ h: Math.round((Math.atan2(y, x) * 180) / Math.PI + 360) % 360, s: Math.round(s / weight) }))
  if (!colours.length) return HOUSE_COLOURS
  const apart = (a, b) => Math.min(Math.abs(a.h - b.h), 360 - Math.abs(a.h - b.h))
  const [main] = colours
  return [main, colours.find((colour) => apart(colour, main) >= 40) ?? { h: (main.h + 45) % 360, s: main.s }]
}

const paint = ({ h, s }, l, alpha = 1) => `hsl(${h} ${Math.max(45, Math.min(85, s))}% ${l}% / ${alpha})`

/** Loads a picture so that its pixels may be read, or null: the ticket then goes without. */
async function load(url) {
  if (!url) return null
  const picture = new Image()
  picture.crossOrigin = 'anonymous'
  picture.src = url
  return picture.decode().then(() => picture, () => null)
}

function coloursOf(picture) {
  if (!picture) return HOUSE_COLOURS
  const canvas = new OffscreenCanvas(32, 48)
  const context = canvas.getContext('2d')
  context.drawImage(picture, 0, 0, 32, 48)
  return dominantColours(context.getImageData(0, 0, 32, 48).data)
}

/**
 * Draws a ticket to keep, in the colours of its film, and returns {blob, colours}. It has no code: people share it, and
 * the code opens the door.
 */
export async function drawFoilTicket(booking, pictureUrl, isRtl) {
  const display = "'Big Shoulders Variable', 'IBM Plex Sans Arabic', Impact, sans-serif"
  const text = "'Hanken Grotesk Variable', 'IBM Plex Sans Arabic', sans-serif"
  const details = [
    [t('Day'), formatDay(booking.startsAt)], [t('Time'), formatTime(booking.startsAt)], [t('Hall'), booking.hallName],
    [booking.seats.length === 1 ? t('Seat') : t('Seats'), booking.seats.map((seat) => seat.label).join(', ')],
  ]
  const words = details.flat().join(' ') + booking.movieTitle
  const [picture] = await Promise.all([load(pictureUrl), ...[`850 80px ${display}`, `400 24px ${text}`, `700 40px ${text}`]
    .map((font) => document.fonts.load(font, words).catch(() => {}))])
  const colours = coloursOf(picture)
  const [main, second] = colours

  const canvas = document.createElement('canvas')
  canvas.width = WIDTH
  canvas.height = HEIGHT
  const c = canvas.getContext('2d')
  // Everything is placed for reading from the left; for Arabic, places and text turn around, the picture doesn't
  const x = (from, width = 0) => (isRtl ? WIDTH - from - width : from)
  c.direction = isRtl ? 'rtl' : 'ltr'
  c.textAlign = 'start'

  c.fillStyle = paint(main, 13)
  c.fillRect(0, 0, WIDTH, HEIGHT)
  // Fine lines like on a banknote
  c.lineWidth = 1.5
  for (let line = 0; line < 26; line++) {
    c.strokeStyle = paint(line % 2 ? main : second, 60, 0.16)
    c.beginPath()
    for (let i = 0; i <= WIDTH - PICTURE; i += 8) {
      c.lineTo(x(PICTURE + i), HEIGHT / 2 + Math.sin(i / 95 + line * 0.24) * (70 + line * 9) + Math.sin(i / 37) * 14)
    }
    c.stroke()
  }
  foil(c, main, second)

  if (picture) {
    const scale = Math.max(PICTURE / picture.width, HEIGHT / picture.height)
    const [width, height] = [PICTURE / scale, HEIGHT / scale]
    c.drawImage(picture, (picture.width - width) / 2, (picture.height - height) / 2, width, height, x(0, PICTURE), 0, PICTURE, HEIGHT)
  } else {
    c.fillStyle = paint(main, 22)
    c.fillRect(x(0, PICTURE), 0, PICTURE, HEIGHT)
    c.fillStyle = paint(second, 70)
    c.font = `850 96px ${display}`
    c.fillText('CinemaKo', x(48), HEIGHT - 60, PICTURE - 96)
  }

  const left = PICTURE + 64
  const room = WIDTH - left - 64
  const { size, lines } = fitTitle(c, booking.movieTitle, room, display)
  const shine = c.createLinearGradient(x(left), 0, x(left + room), 180)
  for (const [at, colour] of [[0, paint(main, 78)], [0.3, '#fff'], [0.55, paint(second, 72)], [0.8, '#fff'], [1, paint(main, 74)]]) shine.addColorStop(at, colour)
  c.fillStyle = shine
  c.font = `850 ${size}px ${display}`
  lines.forEach((line, i) => c.fillText(line, x(left), 70 + size * 0.8 + i * size * 0.95))

  details.forEach(([name, value], i) => {
    const column = left + (i % 2) * (room * 0.62)
    const row = 372 + Math.floor(i / 2) * 92
    const width = i % 2 ? room * 0.38 : room * 0.58
    c.fillStyle = paint(main, 80)
    c.font = `500 24px ${text}`
    c.fillText(name, x(column), row, width)
    c.fillStyle = CREAM
    c.font = `700 38px ${text}`
    c.fillText(value, x(column), row + 40, width)
  })
  c.fillStyle = paint(second, 76)
  c.font = `500 22px ${text}`
  c.fillText(t('CinemaKo, Tunis. A souvenir, not for entry.'), x(left), HEIGHT - 28, room)

  // The holes of the tear line, and the bites out of the edges
  c.globalCompositeOperation = 'destination-out'
  for (let y = 20; y < HEIGHT; y += 20) dot(c, x(PICTURE), y, 4)
  for (const y of [0, HEIGHT]) dot(c, x(PICTURE), y, 26)
  for (let y = 30; y < HEIGHT; y += 36) for (const side of [0, WIDTH]) dot(c, side, y, 10)

  const blob = await new Promise((done) => canvas.toBlob(done, 'image/png'))
  if (!blob) throw new Error('The ticket could not be drawn')
  return { blob, colours: [paint(main, 70), paint(second, 72)] }
}

/** Streaks of light, so the saved picture looks like foil too. */
function foil(c, main, second) {
  const light = c.createLinearGradient(PICTURE * 0.6, 0, WIDTH, HEIGHT)
  const stops = [[0, main, 0], [0.22, main, 0.34], [0.3, second, 0.1], [0.46, second, 0.42], [0.54, main, 0.05], [0.72, main, 0.3], [0.82, second, 0.36], [1, second, 0]]
  for (const [at, colour, alpha] of stops) light.addColorStop(at, paint(colour, 55, alpha))
  c.globalCompositeOperation = 'screen'
  c.fillStyle = light
  c.fillRect(0, 0, WIDTH, HEIGHT)
  c.globalCompositeOperation = 'source-over'
}

function dot(c, x, y, radius) {
  c.beginPath()
  c.arc(x, y, radius, 0, Math.PI * 2)
  c.fill()
}

/** The largest size at which the title fits in one or two lines. */
function fitTitle(c, title, room, family) {
  const words = title.split(' ')
  for (let size = 132; size > 48; size -= 4) {
    c.font = `850 ${size}px ${family}`
    if (c.measureText(title).width <= room) return { size, lines: [title] }
    if (size > 112) continue // two lines need more height
    for (let i = words.length - 1; i > 0; i--) {
      const lines = [words.slice(0, i).join(' '), words.slice(i).join(' ')]
      if (lines.every((line) => c.measureText(line).width <= room)) return { size, lines }
    }
  }
  c.font = `850 48px ${family}`
  let short = title
  while (short.length > 1 && c.measureText(`${short}…`).width > room) short = short.slice(0, -1)
  return { size: 48, lines: [`${short.trim()}…`] }
}
