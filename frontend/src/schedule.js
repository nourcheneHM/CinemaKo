const DAY_HOURS = 24
const HOUR = 3_600_000

/** Midnight, local time, of the Monday of this date's week, some weeks later or earlier. */
export function monday(date, weeks = 0) {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate() - ((date.getDay() + 6) % 7) + weeks * 7)
}

/**
 * Places blocks on the seven days from start: {days: [{date, parts: [{block, from, to}]}], first, last}. from and to are
 * hours after midnight. A block that runs past midnight gets a part on each day. first and last are the hours to show.
 */
export function layoutWeek(blocks, start) {
  const days = Array.from({ length: 7 }, (_, i) => {
    const date = new Date(start.getFullYear(), start.getMonth(), start.getDate() + i)
    const hours = (iso) => Math.min(DAY_HOURS, Math.max(0, (new Date(iso) - date) / HOUR))
    const parts = blocks.map((block) => ({ block, from: hours(block.startsAt), to: hours(block.endsAt) })).filter((part) => part.to > part.from)
    return { date, parts }
  })
  const parts = days.flatMap((day) => day.parts)
  return {
    days,
    first: Math.min(12, ...parts.map((part) => Math.floor(part.from))),
    last: Math.max(DAY_HOURS, ...parts.map((part) => Math.ceil(part.to))),
  }
}
