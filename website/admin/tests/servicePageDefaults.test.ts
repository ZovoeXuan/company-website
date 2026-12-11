import test from 'node:test'
import assert from 'node:assert/strict'
import {
  createDefaultServicePageDraft,
  extractServiceSlug,
  normalizeServicePageDraft,
  serializeServicePageDraft,
} from '../src/data/servicePageDefaults.ts'

test('extractServiceSlug parses valid service paths and rejects invalid ones', () => {
  assert.equal(extractServiceSlug('/services/core-systems'), 'core-systems')
  assert.equal(extractServiceSlug('/services/Svc-Col-1?tab=1#top'), 'svc-col-1')
  assert.equal(extractServiceSlug('/services/-bad-'), '')
  assert.equal(extractServiceSlug('/products'), '')
  assert.equal(extractServiceSlug(''), '')
})

test('createDefaultServicePageDraft supports custom dynamic slugs with custom titles', () => {
  const custom = createDefaultServicePageDraft('svc-col-1', '智能港口调度')
  assert.equal(custom.pageTitle, '智能港口调度')
  assert.equal(custom.hero.title, '智能港口调度')
  assert.equal(custom.splits.length, 2)
  assert.equal(custom.cardGrid.items.length, 4)

  const builtin = createDefaultServicePageDraft('top-design', '顶层架构设计')
  assert.equal(builtin.pageTitle, '顶层架构设计')
  assert.equal(builtin.hero.title, '顶层架构设计')
})

test('normalizeServicePageDraft and serializeServicePageDraft preserve fields cleanly', () => {
  const draft = normalizeServicePageDraft(
    {
      pageTitle: '供应链数字化管理平台',
      hero: { title: '供应链数字化管理平台', subtitle: '六端协同', image: '/api/public/media/155' },
      splits: [{ title: '单据线上化', lines: ['第一条 ', ''], image: '', bg: 'white', imageSide: 'left' }],
    },
    'scm-platform',
    '备选名称',
  )
  const serialized = serializeServicePageDraft(draft)
  assert.equal(serialized.pageTitle, '供应链数字化管理平台')
  assert.equal(serialized.hero.image, '/api/public/media/155')
  assert.deepEqual(serialized.splits[0].lines, ['第一条'])
  assert.equal(serialized.splits[0].bg, 'white')
  assert.equal(serialized.splits[0].imageSide, 'left')
})
