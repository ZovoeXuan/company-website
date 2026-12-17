import { onBeforeUnmount, ref } from 'vue'
import type {
  AiChatStreamPayload,
  AiDoneEvent,
  AiLeadPrompt,
  AiRecommendedCard,
} from '@/data/types'

const API_BASE = import.meta.env.VITE_API_BASE ?? ''

export interface AiStreamHandlers {
  onStatus?: (data: { phase: string; message: string }) => void
  onToken?: (delta: string) => void
  onCards?: (items: AiRecommendedCard[]) => void
  onLeadPrompt?: (prompt: AiLeadPrompt) => void
  onDone?: (done: AiDoneEvent) => void
  onError?: (message: string) => void
}

export function useAiStream() {
  const streaming = ref(false)
  let abortCtrl: AbortController | null = null

  function abort() {
    if (abortCtrl) {
      abortCtrl.abort()
      abortCtrl = null
    }
    streaming.value = false
  }

  function dispatchBlock(rawBlock: string, handlers: AiStreamHandlers) {
    const lines = rawBlock.split('\n')
    let eventName = 'message'
    const dataLines: string[] = []

    for (const line of lines) {
      if (!line || line.startsWith(':')) continue
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).trimStart())
      }
    }

    if (dataLines.length === 0) return
    const rawData = dataLines.join('\n')
    let parsed: any = null
    try {
      parsed = JSON.parse(rawData)
    } catch {
      return
    }

    if (eventName === 'status') {
      handlers.onStatus?.({
        phase: String(parsed?.phase || 'thinking'),
        message: String(parsed?.message || ''),
      })
    } else if (eventName === 'token') {
      const delta = typeof parsed?.delta === 'string' ? parsed.delta : ''
      if (delta) handlers.onToken?.(delta)
    } else if (eventName === 'cards') {
      const items = Array.isArray(parsed?.items) ? (parsed.items as AiRecommendedCard[]) : []
      handlers.onCards?.(items)
    } else if (eventName === 'lead_prompt') {
      handlers.onLeadPrompt?.({
        enabled: Boolean(parsed?.enabled),
        title: String(parsed?.title || '需要专属方案演示？'),
        prefillDemand: String(parsed?.prefillDemand || ''),
      })
    } else if (eventName === 'done') {
      handlers.onDone?.({
        logId: String(parsed?.logId || ''),
        hitStatus: String(parsed?.hitStatus || 'HIT'),
        citations: Array.isArray(parsed?.citations) ? parsed.citations : [],
      })
    }
  }

  async function startStream(payload: AiChatStreamPayload, handlers: AiStreamHandlers): Promise<void> {
    abort()
    const ctrl = new AbortController()
    abortCtrl = ctrl
    streaming.value = true

    try {
      const res = await fetch(`${API_BASE}/api/public/ai/chat/stream`, {
        method: 'POST',
        credentials: 'include',
        headers: {
          'Content-Type': 'application/json',
          Accept: 'text/event-stream',
        },
        body: JSON.stringify(payload),
        signal: ctrl.signal,
        cache: 'no-store',
      })

      if (!res.ok) {
        let friendly = '抱歉，AI 顾问暂时繁忙，请稍后再试。'
        if (res.status === 429) {
          friendly = '提问过于频繁，请稍候片刻再试，或直接点击「立即咨询」联系专属顾问。'
        } else {
          try {
            const errJson = await res.json()
            if (errJson?.message) friendly = String(errJson.message)
          } catch {
            // keep default friendly message
          }
        }
        handlers.onError?.(friendly)
        return
      }

      if (!res.body) {
        handlers.onError?.('当前网络环境不支持流式响应，请稍后重试。')
        return
      }

      const reader = res.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''

      while (true) {
        const { done, value } = await reader.read()
        if (value) {
          buffer += decoder.decode(value, { stream: !done }).replace(/\r\n/g, '\n')
          let splitIdx = buffer.indexOf('\n\n')
          while (splitIdx !== -1) {
            const block = buffer.slice(0, splitIdx)
            buffer = buffer.slice(splitIdx + 2)
            dispatchBlock(block, handlers)
            splitIdx = buffer.indexOf('\n\n')
          }
        }
        if (done) {
          buffer += decoder.decode().replace(/\r\n/g, '\n')
          if (buffer.trim()) {
            const trailing = buffer.split('\n\n')
            for (const block of trailing) {
              if (block.trim()) dispatchBlock(block, handlers)
            }
          }
          break
        }
      }
    } catch (err: any) {
      if (err?.name === 'AbortError') return
      handlers.onError?.('网络连接异常，请检查网络后重试，或点击「立即咨询」联系我们。')
    } finally {
      if (abortCtrl === ctrl) {
        abortCtrl = null
        streaming.value = false
      }
    }
  }

  onBeforeUnmount(abort)

  return {
    streaming,
    startStream,
    abort,
  }
}
