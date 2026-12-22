import { describe, expect, it } from 'vitest'
import { filterRows, isLate, parseNumber, sumRows } from './ppw.js'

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
    expect(filterRows(rows, 'demo', false)).toEqual([rows[0]])
    expect(filterRows(rows, '示例', true)).toEqual([rows[1]])
    expect(sumRows(rows)).toEqual({ output: 100, hours: 1.5 })
  })
  it('marks only past due dates as late', () => {
    expect(isLate({ dueDate: '2026-12-20' }, '2026-12-21')).toBe(true)
    expect(isLate({ dueDate: '2026-12-21' }, '2026-12-21')).toBe(false)
    expect(isLate({ dueDate: null }, '2026-12-21')).toBe(false)
  })
})
