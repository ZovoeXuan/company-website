import test from 'node:test'
import assert from 'node:assert/strict'
import {
  escapeCsvCell,
  formatApiError,
  formatSize,
  formatTime,
  toUtcDateBoundary,
  todayLocalDate,
} from '../src/utils/format.ts'

test('escapeCsvCell neutralizes spreadsheet formula injection and quotes special chars', () => {
  assert.equal(escapeCsvCell('=CMD("calc")'), `"'=CMD(""calc"")"`)
  assert.equal(escapeCsvCell('+1+1'), `'+1+1`)
  assert.equal(escapeCsvCell('-2+3'), `'-2+3`)
  assert.equal(escapeCsvCell('@SUM(A1:A2)'), `'@SUM(A1:A2)`)
  assert.equal(escapeCsvCell('hello, "world"'), `"hello, ""world"""`)
  assert.equal(escapeCsvCell('普通公司名称'), '普通公司名称')
  assert.equal(escapeCsvCell(null), '')
})

test('formatSize and formatTime handle edge cases cleanly', () => {
  assert.equal(formatSize(0), '0 B')
  assert.equal(formatSize(512), '512 B')
  assert.equal(formatSize(2048), '2.0 KB')
  assert.equal(formatSize(5 * 1024 * 1024), '5.00 MB')
  assert.equal(formatTime(null), '-')
  assert.match(formatTime('2026-11-22T08:09:10Z'), /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/)
})

test('toUtcDateBoundary and todayLocalDate return valid ISO / YYYY-MM-DD formats', () => {
  const start = toUtcDateBoundary('2026-11-22', false)
  const end = toUtcDateBoundary('2026-11-22', true)
  assert.ok(new Date(end).getTime() - new Date(start).getTime() === 86_400_000 - 1)
  assert.match(todayLocalDate(), /^\d{4}-\d{2}-\d{2}$/)
})

test('formatApiError formats fieldErrors and requestId consistently', () => {
  const err = Object.assign(new Error('校验失败'), {
    status: 400,
    code: 'VALIDATION_ERROR',
    requestId: 'req-123',
    fieldErrors: [{ field: 'phone', message: '手机号格式不正确' }],
  })
  assert.equal(formatApiError(err), '校验失败（phone：手机号格式不正确） [req-123]')
  assert.equal(formatApiError(new Error('网络断开')), '网络断开')
  assert.equal(formatApiError(null, '默认兜底'), '默认兜底')
})
