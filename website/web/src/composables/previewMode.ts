const PREVIEW_STORAGE_KEY = 'cms_preview_mode'
let memoryDraftMode = false

export function markDraftPreviewActive(): void {
  memoryDraftMode = true
  if (typeof window === 'undefined') return
  try {
    window.sessionStorage.setItem(PREVIEW_STORAGE_KEY, 'draft')
  } catch {
    // ignore storage quota/privacy restrictions
  }
}

export function syncPreviewModeFromUrl() {
  if (typeof window === 'undefined') return
  const mode = new URLSearchParams(window.location.search).get('preview')
  if (mode === 'draft') {
    markDraftPreviewActive()
  } else if (mode === 'live') {
    memoryDraftMode = false
    try {
      window.sessionStorage.removeItem(PREVIEW_STORAGE_KEY)
    } catch {
      // ignore
    }
  }
}

export function isDraftPreviewMode(): boolean {
  if (typeof window === 'undefined') return false
  const mode = new URLSearchParams(window.location.search).get('preview')
  if (mode === 'live') return false
  if (mode === 'draft') {
    markDraftPreviewActive()
    return true
  }
  if (memoryDraftMode) return true
  try {
    if (window.sessionStorage.getItem(PREVIEW_STORAGE_KEY) === 'draft') {
      memoryDraftMode = true
      return true
    }
    return false
  } catch {
    return false
  }
}

export function rewriteDraftMediaUrls<T>(value: T): T {
  if (typeof value === 'string') {
    const replaced = value.replace(
      /\/api\/public\/media\/(\d+)/g,
      '/api/admin/media/$1/file',
    )
    if (!replaced.includes('data-media-id=')) {
      return replaced as unknown as T
    }
    return replaced.replace(/<(img|video)\b([^>]*)>/gi, (full, tag, attrs) => {
      const m = attrs.match(/\bdata-media-id=["'](\d+)["']/i)
      if (!m || /\bsrc\s*=/i.test(attrs)) return full
      return `<${tag}${attrs} src="/api/admin/media/${m[1]}/file">`
    }) as unknown as T
  }
  if (Array.isArray(value)) {
    return value.map((item) => rewriteDraftMediaUrls(item)) as unknown as T
  }
  if (value && typeof value === 'object') {
    const out: Record<string, unknown> = {}
    for (const [k, v] of Object.entries(value as Record<string, unknown>)) {
      out[k] = rewriteDraftMediaUrls(v)
    }
    return out as T
  }
  return value
}
