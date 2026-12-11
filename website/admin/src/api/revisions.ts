import { get, post } from '@/api/http'

export interface DraftConfigItem {
  key: string
  label: string
  adminPath: string
  status: string
  draftVersion: number
  publishedVersion: number | null
  lockVersion: number
  hasUnpublishedChanges: boolean
  publishedAt: string | null
  revisionCount: number
}

export interface DraftContentItem {
  id: string
  contentType: string
  typeLabel: string
  slug: string
  title: string
  adminPath: string
  status: string
  draftVersion: number
  publishedVersion: number | null
  lockVersion: number
  hasUnpublishedChanges: boolean
  updatedAt: string | null
  publishedAt: string | null
  revisionCount: number
}

export interface DraftCategoryItem {
  id: string
  categoryType: string
  name: string
  publishedName: string | null
  status: string
  draftVersion: number
  publishedVersion: number | null
  lockVersion: number
  hasUnpublishedChanges: boolean
}

export interface AllDraftsResponse {
  configs: DraftConfigItem[]
  pendingConfigs: DraftConfigItem[]
  pendingContents: DraftContentItem[]
  publishedContents: DraftContentItem[]
  pendingCategories: DraftCategoryItem[]
  counts: {
    pendingConfigs: number
    pendingContents: number
    pendingCategories: number
    totalPending: number
  }
}

export interface RevisionItem {
  id: string
  targetKind: 'CONFIG' | 'CONTENT'
  targetId: string
  targetKey: string
  versionNo: number
  title: string
  publishedByName: string | null
  publishedAt: string | null
  summary: string
  snapshot: Record<string, any>
}

export interface RevisionListResponse {
  targetKind: 'CONFIG' | 'CONTENT'
  targetKey: string
  targetId: string
  targetTitle: string
  currentPublishedVersion: number | null
  currentDraftVersion: number
  items: RevisionItem[]
}

export interface RestoreRevisionResponse {
  restored: boolean
  targetKind: 'CONFIG' | 'CONTENT'
  targetKey: string
  targetId: string
  fromVersion: number
  published: boolean
}

export function getAllDrafts() {
  return get<AllDraftsResponse>('/api/admin/drafts')
}

export function listRevisions(params: {
  targetKind: 'CONFIG' | 'CONTENT'
  targetKey?: string
  targetId?: string
}) {
  const qs = new URLSearchParams()
  qs.set('targetKind', params.targetKind)
  if (params.targetKey) qs.set('targetKey', params.targetKey)
  if (params.targetId) qs.set('targetId', params.targetId)
  return get<RevisionListResponse>(`/api/admin/revisions?${qs.toString()}`)
}

export function restoreRevision(id: string, publish = false) {
  return post<RestoreRevisionResponse>(
    `/api/admin/revisions/${encodeURIComponent(id)}/restore?publish=${publish ? 'true' : 'false'}`,
    {},
  )
}

export function discardConfigDraft<T = Record<string, unknown>>(key: string, expectedLockVersion: number) {
  return post<T>(`/api/admin/configs/${encodeURIComponent(key)}/discard-draft`, { expectedLockVersion })
}

export function discardContentDraft<T = Record<string, unknown>>(id: string, expectedLockVersion: number) {
  return post<T>(`/api/admin/contents/${encodeURIComponent(id)}/discard-draft`, { expectedLockVersion })
}

export function resetConfigVersion<T = Record<string, unknown>>(key: string, expectedLockVersion: number) {
  return post<T>(`/api/admin/configs/${encodeURIComponent(key)}/reset-version`, { expectedLockVersion })
}

export function resetContentVersion<T = Record<string, unknown>>(id: string | number, expectedLockVersion: number) {
  return post<T>(`/api/admin/contents/${encodeURIComponent(String(id))}/reset-version`, { expectedLockVersion })
}
