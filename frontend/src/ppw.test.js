import { describe, expect, it } from 'vitest'
import { COLUMNS, filterRows, flatten, isLate, normalizeDate, parseNumber, sortRows, sumRows, valueOptions } from './ppw.js'
import zhCn from './messages.zh-CN.json'

const rows = [
  { orderNo: 'A-1001', customer: 'Customer A', productCode: 'DEMO-902', cycleTime: 12, standardOutput: 100, estimatedHours: 1.5 },
  { orderNo: 'A-1002', customer: '示例客户', productCode: '901-X1', cycleTime: null, standardOutput: null, estimatedHours: null }
]

describe('PPW ledger helpers', () => {
  it('reads typed numbers and treats an empty entry as a reset', () => {
    expect(parseNumber(' 1,250.5 ')).toBe(1250.5)
    expect(parseNumber('0')).toBe(0)
    expect(parseNumber('  ')).toBeNull()
    for (const bad of ['-1', 'abc', '1e5', '1.2.3']) expect(parseNumber(bad), bad).toBeNaN()
  })
  it('filters by text and missing cycle time, and adds up what is known', () => {
    expect(filterRows(rows, { search: 'demo' })).toEqual([rows[0]])
    expect(filterRows(rows, { search: '示例', missingOnly: true })).toEqual([rows[1]])
    expect(sumRows(rows)).toEqual({ output: 100, hours: 1.5 })
  })
  it('marks only past due dates as late', () => {
    expect(isLate({ dueDate: '2026-12-20' }, '2026-12-21')).toBe(true)
    expect(isLate({ dueDate: '2026-12-21' }, '2026-12-21')).toBe(false)
    expect(isLate({ dueDate: null }, '2026-12-21')).toBe(false)
  })

  it('has a translated label for every column', () => {
    for (const c of COLUMNS) expect(zhCn[c.label], c.label).toBeTruthy()
    expect(new Set(COLUMNS.map((c) => c.field)).size).toBe(COLUMNS.length)
  })
  it('turns typed dates into sortable ones and leaves remarks alone', () => {
    const now = new Date(2026, 11, 22)
    expect(normalizeDate('2026/1/7', now)).toBe('2026-01-07')
    expect(normalizeDate('2026.1.7', now)).toBe('2026-01-07')
    expect(normalizeDate('12/25', now)).toBe('2026-12-25')
    expect(normalizeDate('1/7', now)).toBe('2027-01-07')
    for (const other of ['2/30', '13/1', '11/3 sent', 'W52', '']) expect(normalizeDate(other, now)).toBe(other)
  })
  it('filters every column by value, blank and range, and combines the filters', () => {
    const display = (r, c) => (r[c.field] ?? '') === '' ? '' : String(r[c.field])
    const data = [
      { orderNo: 'A', quantity: 9, dueDate: '2026-12-20', texts: { lineGroup: 'L1', kittingRequired: '2026-12-10' } },
      { orderNo: 'B', quantity: 10, dueDate: null, texts: { lineGroup: 'L2', kittingRequired: 'complete' } },
      { orderNo: 'C', quantity: 100, dueDate: '2026-12-30', texts: {} }
    ].map(flatten)
    const found = (filters, except) => filterRows(data, { filters, display, except }).map((r) => r.orderNo).join('')
    for (const c of COLUMNS) expect(found({ [c.field]: { values: ['no such value'] } }), c.field).toBe('')
    expect(found({ lineGroup: { values: ['L1', ''] } })).toBe('AC')
    expect(found({ quantity: { from: 10, to: 100 } })).toBe('BC')
    expect(found({ dueDate: { from: '2026-12-21' } })).toBe('C')
    expect(found({ kittingRequired: { to: '2026-12-31' } })).toBe('A')
    expect(found({ lineGroup: { values: ['L1', ''] }, quantity: { from: 10 } })).toBe('C')
    expect(found({ lineGroup: { values: ['L1'] }, quantity: { from: 10 } }, 'lineGroup')).toBe('BC')
    expect(found({ lineGroup: { values: [] }, quantity: { from: null } })).toBe('ABC')
    expect(valueOptions(data, COLUMNS.find((c) => c.field === 'lineGroup'), display))
      .toEqual([{ value: '', count: 1 }, { value: 'L1', count: 1 }, { value: 'L2', count: 1 }])
  })
  it('sorts numbers by size and keeps empty cells last', () => {
    const data = [{ n: 9 }, { n: null }, { n: 100 }]
    expect(sortRows(data, 'n').map((r) => r.n)).toEqual([9, 100, null])
    expect(sortRows(data, 'n', true).map((r) => r.n)).toEqual([100, 9, null])
    expect(sortRows([{ n: 'W10' }, { n: 'W9' }], 'n').map((r) => r.n)).toEqual(['W9', 'W10'])
  })
})
