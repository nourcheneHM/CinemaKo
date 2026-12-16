const compare = new Intl.Collator(['fr', 'ar'], { numeric: true }).compare

/** What a column shows as text, which is also what a search looks through. */
export const textOf = (column, row) => String((column.text ?? column.value)(row) ?? '')

/** Searches and sorts rows, then cuts out one page. sort is {index, down}: which column, and largest first or not. */
export function arrange(rows, columns, { query = '', sort, page = 0, size = 10 }) {
  const words = query.toLowerCase().split(/\s+/).filter(Boolean)
  const found = rows.filter((row) => {
    const text = columns.map((column) => textOf(column, row)).join(' ').toLowerCase()
    return words.every((word) => text.includes(word))
  })
  if (sort) {
    const { value } = columns[sort.index]
    found.sort((rowA, rowB) => {
      const [a, b] = [value(rowA), value(rowB)]
      if (a == null || b == null) return (a == null) - (b == null) // empty cells last, either way
      const order = typeof a === 'number' ? a - b : compare(a, b)
      return sort.down ? -order : order
    })
  }
  const pages = Math.max(1, Math.ceil(found.length / size))
  const current = Math.min(page, pages - 1) // a search can leave fewer pages
  return { rows: found.slice(current * size, (current + 1) * size), total: found.length, page: current, pages, first: current * size }
}
