import { onBeforeUnmount, onMounted } from 'vue'
import { getPublicVersion } from '@/api/public'
import {
  applyLivePreviewMessage,
  clearLivePreviewCache,
  type LiveScope,
} from '@/composables/livePreviewBridge'
import { isDraftPreviewMode } from '@/composables/previewMode'
import type { PublicVersionInfo } from '@/data/types'

export type VersionKey = 'siteConfigVersion' | 'homeVersion' | 'aboutVersion' | 'contentVersion'

interface Subscriber {
  keys: VersionKey[]
  onChanged: (changedKeys: VersionKey[], force: boolean) => void
}

const subscribers = new Set<Subscriber>()
let latestVersions: PublicVersionInfo | null = null
let latestEtag: string | null = null
let pollTimer: number | null = null
let backoffDelayMs = 4_000
let inFlightCheck: Promise<void> | null = null
let globalListenersAttached = false
let broadcastChannel: BroadcastChannel | null = null

const BASE_POLL_MS = 4_000
const BACKOFF_STEPS_MS = [4_000, 10_000, 30_000]
const SYNC_STORAGE_KEYS = new Set(['site_last_published', 'admin_data_updated'])
const BROADCAST_CHANNEL_NAME = 'company_website_realtime_sync'

function clearPollTimer() {
  if (pollTimer !== null) {
    window.clearTimeout(pollTimer)
    pollTimer = null
  }
}

function scheduleNextPoll() {
  clearPollTimer()
  if (subscribers.size === 0 || document.hidden) return
  pollTimer = window.setTimeout(() => {
    void checkNow()
  }, backoffDelayMs)
}

export async function checkNow(forceAll = false): Promise<void> {
  if (subscribers.size === 0) return
  if (inFlightCheck) return inFlightCheck

  inFlightCheck = (async () => {
    try {
      const res = await getPublicVersion(forceAll ? null : latestEtag)
      latestEtag = res.etag
      backoffDelayMs = BASE_POLL_MS

      if (res.status === 304) {
        if (forceAll) {
          for (const sub of subscribers) {
            sub.onChanged([...sub.keys], true)
          }
        }
        return
      }

      const next = res.data
      if (!latestVersions) {
        latestVersions = next
        if (forceAll) {
          for (const sub of subscribers) {
            sub.onChanged([...sub.keys], true)
          }
        }
        return
      }

      const changed: VersionKey[] = []
      const allKeys: VersionKey[] = ['siteConfigVersion', 'homeVersion', 'aboutVersion', 'contentVersion']
      for (const k of allKeys) {
        if (next[k] !== latestVersions[k]) {
          changed.push(k)
        }
      }
      latestVersions = next

      if (changed.length > 0 || forceAll) {
        for (const sub of subscribers) {
          const matched = sub.keys.filter((k) => changed.includes(k))
          if (matched.length > 0 || forceAll) {
            sub.onChanged(matched.length > 0 ? matched : [...sub.keys], forceAll)
          }
        }
      }
    } catch {
      const idx = BACKOFF_STEPS_MS.indexOf(backoffDelayMs)
      backoffDelayMs =
        idx >= 0 && idx < BACKOFF_STEPS_MS.length - 1 ? BACKOFF_STEPS_MS[idx + 1] : BACKOFF_STEPS_MS[BACKOFF_STEPS_MS.length - 1]
    } finally {
      inFlightCheck = null
      scheduleNextPoll()
    }
  })()

  return inFlightCheck
}

function onVisibilityChange() {
  if (document.hidden) {
    clearPollTimer()
  } else {
    void checkNow(true)
  }
}

function onWindowFocus() {
  if (!document.hidden) {
    void checkNow(true)
  }
}

function onStorageSync(e: StorageEvent) {
  if (e.key && SYNC_STORAGE_KEYS.has(e.key)) {
    void checkNow(true)
  }
}

function onCustomSitePublished() {
  void checkNow(true)
}

function triggerRealtimeNotify(keys: VersionKey[], force = true) {
  for (const sub of subscribers) {
    const matched = sub.keys.filter((k) => keys.includes(k))
    if (matched.length > 0 || force) {
      sub.onChanged(matched.length > 0 ? matched : [...sub.keys], force)
    }
  }
}

function keysForLiveScope(scope: LiveScope): VersionKey[] {
  switch (scope) {
    case 'HOME':
      return ['homeVersion']
    case 'ABOUT':
      return ['aboutVersion', 'siteConfigVersion']
    case 'CONTENT':
    case 'CUSTOMER_ITEM':
      return ['contentVersion', 'homeVersion']
    case 'CONTACT':
      return ['siteConfigVersion']
    case 'SITE':
    case 'NAVIGATION':
    case 'SERVICE_PAGE':
    case 'PRIVACY':
    default:
      return ['siteConfigVersion']
  }
}

function onPreviewRefreshMessage(event: MessageEvent) {
  if (!event.data || typeof event.data !== 'object') return
  if (event.data.type === 'CMS_REFRESH_PREVIEW') {
    clearLivePreviewCache()
    void checkNow(true)
    return
  }
  if (event.data.type === 'CMS_LIVE_PREVIEW_STATE') {
    const scope = applyLivePreviewMessage(event.data)
    if (scope) {
      triggerRealtimeNotify(keysForLiveScope(scope), true)
    }
  }
}

if (typeof window !== 'undefined') {
  window.addEventListener('message', onPreviewRefreshMessage)
}

function attachGlobalListeners() {
  if (globalListenersAttached) return
  globalListenersAttached = true
  document.addEventListener('visibilitychange', onVisibilityChange)
  window.addEventListener('focus', onWindowFocus)
  window.addEventListener('storage', onStorageSync)
  window.addEventListener('site_published', onCustomSitePublished)
  if (typeof BroadcastChannel !== 'undefined' && !broadcastChannel) {
    try {
      broadcastChannel = new BroadcastChannel(BROADCAST_CHANNEL_NAME)
      broadcastChannel.onmessage = () => {
        void checkNow(true)
      }
    } catch {
      broadcastChannel = null
    }
  }
  scheduleNextPoll()
}

function detachGlobalListenersIfEmpty() {
  if (subscribers.size > 0 || !globalListenersAttached) return
  globalListenersAttached = false
  clearPollTimer()
  document.removeEventListener('visibilitychange', onVisibilityChange)
  window.removeEventListener('focus', onWindowFocus)
  window.removeEventListener('storage', onStorageSync)
  window.removeEventListener('site_published', onCustomSitePublished)
  if (broadcastChannel) {
    try {
      broadcastChannel.close()
    } catch {}
    broadcastChannel = null
  }
}

/**
 * 订阅官网发布版本变化：
 * - 基于 `/api/public/version`（ETag/304 + 4s 快速轻量检测，实景工作台发布后秒级同步）
 * - 页面隐藏暂停、切回与聚焦立即补检、兼听 BroadcastChannel 与 storage 事件
 * - 组件卸载时自动清理全部订阅与全局监听器
 */
export function useRealtimeSync(
  keys: VersionKey[],
  onChanged: (changedKeys: VersionKey[], force: boolean) => void,
) {
  const subscriber: Subscriber = { keys, onChanged }

  onMounted(() => {
    subscribers.add(subscriber)
    attachGlobalListeners()
    if (!latestVersions && !document.hidden) {
      void checkNow()
    }
    if (typeof window !== 'undefined' && isDraftPreviewMode() && window.parent !== window) {
      window.parent.postMessage({ type: 'cms-preview:ready', path: window.location.pathname }, '*')
    }
  })

  onBeforeUnmount(() => {
    subscribers.delete(subscriber)
    detachGlobalListenersIfEmpty()
  })
}
