import { del, get, post, put, upload } from './http'

export interface AiEnvStatus {
  enabled: boolean
  baseUrl: string
  chatModel: string
  embeddingModel: string
  embeddingReady: boolean
  apiKeyConfigured: boolean
  timeoutSeconds: number
  temperature: number
}

export interface AiAgentDraft {
  enabled: boolean
  defaultMode: 'FULLSCREEN_AI' | 'HYBRID'
  theme: 'light' | 'dark'
  agentName: string
  welcomeTitle: string
  welcomeSubtitle: string
  voiceEnabled: boolean
  quickPrompts: string[]
  personaPrompt: string
  fallbackMessage: string
  rag: {
    topK: number
    minScore: number
  }
  contextMemoryLimit?: number
  globalSiteSearchEnabled?: boolean
  globalSiteSearchScopes?: string[]
  protocolMode: 'OPENAI_COMPAT' | 'CUSTOM'
  presetProvider: 'OPENAI' | 'DOUBAO' | 'DEEPSEEK' | 'QWEN' | 'OLLAMA' | 'CUSTOM'
  customBaseUrl: string
  customChatPath: string
  customEmbeddingPath: string
  customChatModel: string
  customEmbeddingModel: string
  customHeadersJson: string
  customRequestTemplate: string
  customDeltaJsonPath: string
  customEmbeddingJsonPath: string
}

export interface AiConfigView {
  id: string
  configKey: string
  draft: AiAgentDraft
  published: AiAgentDraft | null
  status: string
  draftVersion: number
  publishedVersion: number | null
  lockVersion: number
  hasUnpublishedChanges: boolean
  publishedAt: string | null
  envStatus: AiEnvStatus
}

export interface AiTestConnectionResult {
  ok: boolean
  mode: string
  model: string
  baseUrl: string
  message: string
  latencyMs: number
}

export type KbDocType = 'MANUAL' | 'FAQ' | 'CMS_SYNC'

export interface KbDocumentSummary {
  id: string
  title: string
  docType: KbDocType
  categoryTag: string
  sourceContentType: string | null
  sourceContentId: string | null
  enabled: boolean
  chunkCount: number
  syncStatus: string
  lastError: string | null
  lockVersion: number
  updatedAt: string | null
}

export interface KbDocumentDetail extends KbDocumentSummary {
  rawContent: string
  createdAt: string | null
}

export interface KbDocumentPayload {
  title: string
  docType?: KbDocType
  categoryTag?: string
  rawContent: string
  enabled?: boolean
  expectedLockVersion?: number
}

export interface KbChunkItem {
  id: string
  documentId: string
  chunkIndex: number
  heading: string
  content: string
  charCount: number
  embeddingModel: string | null
  hasEmbedding: boolean
}

export interface KbSyncResult {
  syncedCount: number
  disabledCount: number
  activeSourceCount: number
}

export interface AiPageResult<T> {
  items: T[]
  page: number
  pageSize: number
  total: number
}

export interface AiCardItem {
  id: string
  contentType: string
  title: string
  summary: string
  coverUrl: string
  url: string
  reason: string
}

export interface AiCitationItem {
  docId?: string
  title?: string
  index?: number
  documentId?: string
  documentTitle?: string
  heading?: string
}

export interface AiMatchedChunk {
  chunkId: string
  documentId: string
  documentTitle: string
  heading: string
  content: string
  score: number
  vectorScore: number
  fulltextScore: number
  keywordScore: number
  sourceOrigin?: 'KB' | 'LIVE_SITE'
}

export interface AiPlaygroundResult {
  reply: string
  hitStatus: string
  latencyMs: number
  modelMode: string
  matchedChunks: AiMatchedChunk[]
  cards: AiCardItem[]
  citations: AiCitationItem[]
}

export interface AiReadinessStatus {
  providerReady: boolean
  activeProviderName: string
  activeProviderModel: string
  activeProviderSource: 'PROVIDER' | 'ENV' | 'NONE'
  lastTestStatus: 'SUCCESS' | 'FAILED' | null
  lastTestLatencyMs: number | null
  kbEnabledCount: number
  kbTotalCount: number
  siteEnabled: boolean
  sitePublished: boolean
  defaultMode: 'FULLSCREEN_AI' | 'HYBRID'
  hasUnpublishedChanges: boolean
}

export interface AiChatLogItem {
  id: string
  sessionId: string
  userQuery: string
  assistantReply: string
  hitStatus: string
  matchedChunkIdsJson: string | null
  recommendedCardsJson: string | null
  latencyMs: number
  feedback: 'UP' | 'DOWN' | null
  convertedFaqDocId: string | null
  matchedDocs?: Array<{ docId: string; title: string }>
  createdAt: string | null
}

// ---------- 就绪状态汇总 ----------

export function getAiReadiness() {
  return get<AiReadinessStatus>('/api/admin/ai/readiness')
}

// ---------- 智能体配置 ----------

export function getAiConfig() {
  return get<AiConfigView>('/api/admin/ai/config')
}

export function saveAiConfigDraft(draft: AiAgentDraft, expectedLockVersion: number) {
  return put<AiConfigView>('/api/admin/ai/config/draft', { draft, expectedLockVersion })
}

export function publishAiConfig(expectedLockVersion: number, expectedDraftVersion: number) {
  return post<AiConfigView>('/api/admin/ai/config/publish', {
    expectedLockVersion,
    expectedDraftVersion,
  })
}

export function testAiConnection() {
  return post<AiTestConnectionResult>('/api/admin/ai/config/test-connection')
}

// ---------- 知识库文档 ----------

export function listAiDocuments(params: {
  docType?: string
  categoryTag?: string
  enabled?: boolean
  keyword?: string
  page?: number
  pageSize?: number
}) {
  const q = new URLSearchParams()
  if (params.docType) q.set('docType', params.docType)
  if (params.categoryTag) q.set('categoryTag', params.categoryTag)
  if (params.enabled !== undefined) q.set('enabled', String(params.enabled))
  if (params.keyword) q.set('keyword', params.keyword)
  if (params.page) q.set('page', String(params.page))
  if (params.pageSize) q.set('pageSize', String(params.pageSize))
  const qs = q.toString()
  return get<AiPageResult<KbDocumentSummary>>(`/api/admin/ai/documents${qs ? `?${qs}` : ''}`)
}

export function createAiDocument(payload: KbDocumentPayload) {
  return post<KbDocumentDetail>('/api/admin/ai/documents', payload)
}

export function getAiDocument(id: string) {
  return get<KbDocumentDetail>(`/api/admin/ai/documents/${encodeURIComponent(id)}`)
}

export function updateAiDocument(id: string, payload: KbDocumentPayload) {
  return put<KbDocumentDetail>(`/api/admin/ai/documents/${encodeURIComponent(id)}`, payload)
}

export function deleteAiDocument(id: string) {
  return del<void>(`/api/admin/ai/documents/${encodeURIComponent(id)}`)
}

export function importAiDocument(file: File, categoryTag?: string) {
  const formData = new FormData()
  formData.append('file', file)
  if (categoryTag?.trim()) formData.append('categoryTag', categoryTag.trim())
  return upload<KbDocumentDetail>('/api/admin/ai/documents/import', formData)
}

export function syncCmsToKb() {
  return post<KbSyncResult>('/api/admin/ai/documents/sync-cms')
}

export function listAiChunks(documentId: string) {
  return get<KbChunkItem[]>(`/api/admin/ai/documents/${encodeURIComponent(documentId)}/chunks`)
}

// ---------- 调教测试台 ----------

export function testAiPlayground(
  message: string,
  history?: Array<{ role: 'user' | 'assistant'; content: string }>,
) {
  return post<AiPlaygroundResult>('/api/admin/ai/playground/test', {
    message,
    history: history ?? [],
  })
}

// ---------- 访客需求池（仅 ADMIN） ----------

export function listAiLogs(params: {
  hitStatus?: string
  feedback?: string
  keyword?: string
  from?: string
  to?: string
  page?: number
  pageSize?: number
}) {
  const q = new URLSearchParams()
  if (params.hitStatus) q.set('hitStatus', params.hitStatus)
  if (params.feedback) q.set('feedback', params.feedback)
  if (params.keyword) q.set('keyword', params.keyword)
  if (params.from) q.set('from', params.from)
  if (params.to) q.set('to', params.to)
  if (params.page) q.set('page', String(params.page))
  if (params.pageSize) q.set('pageSize', String(params.pageSize))
  const qs = q.toString()
  return get<AiPageResult<AiChatLogItem>>(`/api/admin/ai/logs${qs ? `?${qs}` : ''}`)
}

export function convertAiLogToFaq(
  id: string,
  payload?: { title?: string; answer?: string; categoryTag?: string },
) {
  return post<KbDocumentDetail>(`/api/admin/ai/logs/${encodeURIComponent(id)}/to-faq`, payload ?? {})
}
