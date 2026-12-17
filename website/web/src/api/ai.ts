import { apiGet, apiPost } from '@/api/http'
import type { PublicAiConfig } from '@/data/types'

export async function getPublicAiConfig(): Promise<PublicAiConfig> {
  return apiGet<PublicAiConfig>('/api/public/ai/config')
}

export async function submitAiFeedback(payload: {
  logId: string | number
  sessionId: string
  feedback: 'UP' | 'DOWN'
}): Promise<void> {
  const numericLogId = typeof payload.logId === 'number' ? payload.logId : Number(payload.logId)
  await apiPost<null>('/api/public/ai/feedback', {
    logId: Number.isFinite(numericLogId) ? numericLogId : payload.logId,
    sessionId: payload.sessionId,
    feedback: payload.feedback,
  })
}
