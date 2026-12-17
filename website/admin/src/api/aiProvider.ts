import { del, get, post, put } from './http'

export type AiProviderProtocol = 'OPENAI' | 'CUSTOM'
export type AiThinkingMode = 'DEFAULT' | 'ENABLED' | 'DISABLED'
export type AiWireApi = 'CHAT_COMPLETIONS' | 'RESPONSES'

export interface AiProviderAdvanced {
  wireApi?: AiWireApi
  chatPath: string
  embeddingPath: string
  customHeadersJson: string
  customRequestTemplate: string
  deltaJsonPath: string
  embeddingJsonPath: string
  thinkingMode: AiThinkingMode
}

export interface AiModelProvider {
  id: string
  name: string
  remark: string
  protocolType: AiProviderProtocol
  baseUrl: string
  useFullUrl: boolean
  apiKeyMasked: string
  hasApiKey: boolean
  defaultModel: string
  embeddingModel: string
  advancedJson: AiProviderAdvanced
  isActive: boolean
  lastTestStatus: 'SUCCESS' | 'FAILED' | null
  lastTestLatencyMs: number | null
  lockVersion: number
  updatedAt: string | null
}

export interface AiProviderPayload {
  name: string
  remark?: string
  protocolType: AiProviderProtocol
  baseUrl: string
  useFullUrl: boolean
  apiKey?: string
  clearApiKey?: boolean
  defaultModel: string
  embeddingModel?: string
  advancedJson?: Partial<AiProviderAdvanced>
  activateNow?: boolean
  expectedLockVersion?: number
}

export interface AiProviderProbePayload {
  providerId?: number
  protocolType?: AiProviderProtocol
  baseUrl?: string
  useFullUrl?: boolean
  apiKey?: string
  defaultModel?: string
  advancedJson?: Partial<AiProviderAdvanced>
}

export interface AiProviderModelsResult {
  models: string[]
  endpointUrl: string
  count: number
}

export interface AiProviderSpeedResult {
  ok: boolean
  latencyMs: number
  message: string
  model: string
  baseUrl: string
}

export function listAiProviders() {
  return get<AiModelProvider[]>('/api/admin/ai/providers')
}

export function createAiProvider(payload: AiProviderPayload) {
  return post<AiModelProvider>('/api/admin/ai/providers', payload)
}

export function updateAiProvider(id: string, payload: AiProviderPayload) {
  return put<AiModelProvider>(`/api/admin/ai/providers/${encodeURIComponent(id)}`, payload)
}

export function deleteAiProvider(id: string) {
  return del<void>(`/api/admin/ai/providers/${encodeURIComponent(id)}`)
}

export function activateAiProvider(id: string) {
  return post<AiModelProvider>(`/api/admin/ai/providers/${encodeURIComponent(id)}/activate`)
}

export function fetchAiProviderModels(payload: AiProviderProbePayload) {
  return post<AiProviderModelsResult>('/api/admin/ai/providers/fetch-models', payload)
}

export function testAiProviderSpeed(payload: AiProviderProbePayload) {
  return post<AiProviderSpeedResult>('/api/admin/ai/providers/test-speed', payload)
}
