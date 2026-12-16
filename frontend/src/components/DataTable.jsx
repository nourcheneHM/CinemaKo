import { t } from 'i18next'
import { useState } from 'react'
import { arrange, textOf } from '../table.js'
import { Button } from './Button.jsx'
import Icon from './Icon.jsx'
import Status, { Empty, Skeleton } from './Status.jsx'

/**
 * list is a useFetch result. A column has a label and value(row) to sort by; text(row) if it reads differently, and
 * show(row) if it isn't plain text; long if it may be cut anywhere to save room. actions(row) returns the buttons of a row.
 */
export default function DataTable({ list, columns, name, startSort, actions, empty }) {
  const [query, setQuery] = useState('')
  const [sort, setSort] = useState(startSort)
  const [page, setPage] = useState(0)
  if (!list.data) return <Status of={list}><Skeleton className="skeleton-line" lines={8} /></Status>
  if (list.data.length === 0) return empty

  const view = arrange(list.data, columns, { query, sort, page })
  return (
    <div className="data-table">
      <div className="table-tools">
        <div className="search">
          <Icon name="search" />
          <input type="search" aria-label={`${t('Search')}: ${name}`} placeholder={t('Search')} value={query}
            onChange={(event) => { setQuery(event.target.value); setPage(0) }} />
        </div>
        {/* On phones the column heads, and with them the sort buttons, are hidden */}
        <select className="phone-sort" aria-label={t('Sort by')} value={sort ? `${sort.index} ${sort.down}` : ''}
          onChange={(event) => { const [index, down] = event.target.value.split(' '); setSort({ index: Number(index), down: down === 'true' }) }}>
          {columns.flatMap((column, index) => [false, true].map((down) => (
            <option key={`${index} ${down}`} value={`${index} ${down}`}>{`${column.label} ${down ? '↓' : '↑'}`}</option>
          )))}
        </select>
      </div>
      <table>
        <caption className="sr-only">{name}</caption>
        <thead>
          <tr>
            {columns.map((column, index) => {
              const sorted = sort?.index === index
              return (
                <th key={column.label} scope="col" aria-sort={sorted ? (sort.down ? 'descending' : 'ascending') : undefined}>
                  <button type="button" onClick={() => { setSort({ index, down: sorted && !sort.down }); setPage(0) }}>
                    {column.label}<span aria-hidden="true">{sorted ? (sort.down ? '↓' : '↑') : ''}</span>
                  </button>
                </th>
              )
            })}
            {actions && <th scope="col"><span className="sr-only">{t('Actions')}</span></th>}
          </tr>
        </thead>
        <tbody>
          {view.rows.map((row) => (
            <tr key={row.id}>
              {columns.map((column) => <td key={column.label} data-label={column.label} className={column.long ? 'can-break' : undefined}>{column.show ? column.show(row) : textOf(column, row)}</td>)}
              {actions && <td className="row-actions">{actions(row)}</td>}
            </tr>
          ))}
        </tbody>
      </table>
      {view.total === 0 && (
        <Empty icon="search" title={t('Nothing matches “{{query}}”', { query })} action={<Button onClick={() => setQuery('')}>{t('Clear the search')}</Button>} />
      )}
      {view.total > 0 && (
        <div className="pager">
          <p className="quiet" role="status">{t('{{from}} to {{to}} of {{total}}', { from: view.first + 1, to: view.first + view.rows.length, total: view.total })}</p>
          {view.pages > 1 && (
            <>
              <Button disabled={view.page === 0} onClick={() => setPage(view.page - 1)}>{t('Previous')}</Button>
              <Button disabled={view.page === view.pages - 1} onClick={() => setPage(view.page + 1)}>{t('Next')}</Button>
            </>
          )}
        </div>
      )}
    </div>
  )
}
