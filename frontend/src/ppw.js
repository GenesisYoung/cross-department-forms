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

export function filterRows(rows, search, missingOnly) {
  const q = search.trim().toLowerCase()
  return rows.filter((r) => (!missingOnly || r.cycleTime === null) &&
    (!q || [r.orderNo, r.customer, r.customerItem, r.productCode, r.description].some((v) => v?.toLowerCase().includes(q))))
}

export function sumRows(rows) {
  return rows.reduce((t, r) => ({ output: t.output + (r.standardOutput ?? 0), hours: t.hours + (r.estimatedHours ?? 0) }), { output: 0, hours: 0 })
}
