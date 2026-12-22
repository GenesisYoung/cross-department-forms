/** Local calendar date as YYYY-MM-DD, comparable with the ERP's dates. */
function today() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
export const isLate = (row, now = today()) => !!row.dueDate && row.dueDate < now

/** Null for an empty entry (back to the calculated value), NaN for anything that is not a number of 0 or more. */
export function parseNumber(text) {
  const s = text.trim().replace(/[,，\s]/g, '')
  if (!s) return null
  return /^\d*\.?\d+$|^\d+\.$/.test(s) ? Number(s) : NaN
}

/**
 * The ledger columns in display order. kind decides sorting and the range filter; edit is set on the columns the ERP
 * does not have. Text columns that usually hold a date have dates: true.
 */
const text = (field, label, width, dates = false) => ({ field, label, width, kind: dates ? 'date' : 'text', edit: 'text', dates })
const number = (field, label, width, digits) => ({ field, label, width, digits, kind: 'number', edit: 'number', pinned: true })
export const COLUMNS = [
  { field: 'orderNo', label: 'Order no.', width: 130, kind: 'text', first: true },
  { field: 'customer', label: 'Customer', width: 120, kind: 'text' },
  { field: 'productCode', label: 'Product code', width: 180, kind: 'text' },
  { field: 'quantity', label: 'Order qty', width: 115, kind: 'number', digits: 0 },
  { field: 'producedQty', label: 'Produced', width: 120, kind: 'number', digits: 0 },
  { field: 'dueDate', label: 'Due date', width: 120, kind: 'date' },
  { field: 'description', label: 'Description', width: 260, kind: 'text' },
  text('lineGroup', 'Line group', 120),
  text('prePlan', 'Pre-plan (material pull)', 135),
  text('salesPlan', 'Sales plan', 120),
  text('processingCycle', 'Processing cycle', 130),
  text('kittingRequired', 'Required kitting date', 135, true),
  text('kittingPromised', 'Promised kitting date', 135, true),
  text('notes', 'Remarks', 180),
  text('followUp1', 'Die-cast blanks + powder coating', 160),
  text('followUp2', 'Hardware & packaging, etc.', 160),
  text('followUp3', 'Electronics + injection molding, etc.', 160),
  text('testHistory', 'New product / test history', 150),
  text('drawings', 'Drawings', 120),
  text('packagingDocs', 'Packaging docs (ERP order)', 145, true),
  text('packagingPurchase', 'Packaging (purchasing)', 145, true),
  text('bareLampBom', 'Bare lamp BOM (ERP order)', 145, true),
  text('bareLampPurchase', 'Bare lamp (purchasing)', 145, true),
  text('specialReminder', 'Special reminders', 180),
  { field: 'orderDate', label: 'Order date', width: 120, kind: 'date' },
  { field: 'customerItem', label: 'Customer item no.', width: 135, kind: 'text' },
  { field: 'salesperson', label: 'Salesperson', width: 125, kind: 'text' },
  number('cycleTime', 'Cycle time (s)', 110, 2),
  number('conversionFactor', 'Conversion factor', 115, 2),
  number('standardOutput', 'Standard output', 110, 0),
  number('estimatedHours', 'Estimated hours', 115, 2)
]

/** The planning columns arrive in their own object; the table wants them next to the other fields. */
export const flatten = (row) => ({ ...row, ...row.texts })

/**
 * Excel-like date entry: 2026/1/7 and 1/7 become 2026-01-07, so dates sort and filter correctly. Without a year, the
 * one closest to today is used. Anything else, such as a remark, stays as typed.
 */
export function normalizeDate(input, now = new Date()) {
  const s = input.trim()
  const m = /^(?:(\d{4})[-/.])?(\d{1,2})[-/](\d{1,2})$/.exec(s) ?? /^(\d{4})\.(\d{1,2})\.(\d{1,2})$/.exec(s)
  if (!m) return s
  const date = (y) => {
    const d = new Date(y, m[2] - 1, m[3])
    return d.getMonth() === m[2] - 1 && d.getDate() === Number(m[3]) ? d : null
  }
  const y = now.getFullYear()
  const candidates = (m[1] ? [Number(m[1])] : [y - 1, y, y + 1]).map(date).filter(Boolean)
  if (!candidates.length) return s
  const d = candidates.reduce((a, b) => (Math.abs(b - now) < Math.abs(a - now) ? b : a))
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const isEmpty = (v) => v === null || v === undefined || v === ''
const ISO = /^\d{4}-\d{2}-\d{2}$/

/** A filter is { values, from, to }: values are displayed texts ('' = blank cells), from and to are inclusive. */
export const isFiltering = (f) => !!f && (f.values?.length > 0 || !isEmpty(f.from) || !isEmpty(f.to))

function matches(row, column, filter, display) {
  if (filter.values?.length && !filter.values.includes(display(row, column))) return false
  if (isEmpty(filter.from) && isEmpty(filter.to)) return true
  const v = row[column.field]
  if (isEmpty(v) || (column.kind === 'date' && !ISO.test(v))) return false
  return (isEmpty(filter.from) || v >= filter.from) && (isEmpty(filter.to) || v <= filter.to)
}

/** except: a column whose own filter is ignored, to list the values that can still be chosen there. */
export function filterRows(rows, { search = '', missingOnly = false, filters = {}, display = (r, c) => r[c.field], except = null } = {}) {
  const q = search.trim().toLowerCase()
  const active = COLUMNS.filter((c) => c.field !== except && isFiltering(filters[c.field]))
  return rows.filter((r) => (!missingOnly || r.cycleTime === null) &&
    (!q || [r.orderNo, r.customer, r.customerItem, r.productCode, r.description].some((v) => v?.toLowerCase().includes(q))) &&
    active.every((c) => matches(r, c, filters[c.field], display)))
}

/** Empty cells always come last. */
export function sortRows(rows, field, descending) {
  if (!field) return rows
  const sign = descending ? -1 : 1
  return [...rows].sort((a, b) => {
    const [x, y] = [a[field], b[field]]
    if (isEmpty(x) || isEmpty(y)) return isEmpty(x) - isEmpty(y)
    return sign * (typeof x === 'number' ? x - y : x.localeCompare(y, undefined, { numeric: true }))
  })
}

/** Distinct displayed values with their row counts, in sorted order, blanks first. */
export function valueOptions(rows, column, display) {
  const counts = new Map()
  for (const r of sortRows(rows, column.field)) {
    const v = display(r, column)
    counts.set(v, (counts.get(v) ?? 0) + 1)
  }
  const blank = counts.get('')
  counts.delete('')
  return [...(blank ? [{ value: '', count: blank }] : []), ...[...counts].map(([value, count]) => ({ value, count }))]
}

export function sumRows(rows) {
  return rows.reduce((t, r) => ({ output: t.output + (r.standardOutput ?? 0), hours: t.hours + (r.estimatedHours ?? 0) }), { output: 0, hours: 0 })
}
