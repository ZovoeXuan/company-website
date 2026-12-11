import { markDraftPreviewActive, rewriteDraftMediaUrls } from '@/composables/previewMode'

export interface LivePreviewOverrides {
  SITE?: Record<string, any>
  NAVIGATION?: Record<string, any>
  HOME?: Record<string, any>
  SERVICE_PAGES: Record<string, Record<string, any> | null>
  ABOUT?: Record<string, any>
  CONTACT?: Record<string, any>
  PRIVACY?: Record<string, any>
  CONTENTS: Record<string, { contentType: string; data: Record<string, any> }>
  CUSTOMER_ITEM?: {
    id: string
    title: string
    logoUrl: string
    logoAlt: string
  }
}

export const liveOverrides: LivePreviewOverrides = {
  SERVICE_PAGES: {},
  CONTENTS: {},
}

export const liveBaseCache = new Map<string, any>()

export type LiveScope =
  | 'SITE'
  | 'NAVIGATION'
  | 'HOME'
  | 'SERVICE_PAGE'
  | 'ABOUT'
  | 'CONTACT'
  | 'PRIVACY'
  | 'CONTENT'
  | 'CUSTOMER_ITEM'

const scopeListeners = new Set<(scope: LiveScope) => void>()

export function isVideoMediaUrl(url?: string | null): boolean {
  if (!url) return false
  const s = url.trim().toLowerCase()
  return s.endsWith('#video') || /\.(mp4|webm)(?:$|\?|#)/.test(s)
}

export function clearLivePreviewCache() {
  liveBaseCache.clear()
  liveOverrides.SITE = undefined
  liveOverrides.NAVIGATION = undefined
  liveOverrides.HOME = undefined
  liveOverrides.ABOUT = undefined
  liveOverrides.CONTACT = undefined
  liveOverrides.PRIVACY = undefined
  liveOverrides.CUSTOMER_ITEM = undefined
  liveOverrides.SERVICE_PAGES = {}
  liveOverrides.CONTENTS = {}
}

export function applyLivePreviewMessage(msg: any): LiveScope | null {
  if (!msg || typeof msg !== 'object') return null
  const resolved = msg.state && typeof msg.state === 'object' ? { ...msg, ...msg.state } : msg
  const scope = resolved.scope as LiveScope | undefined
  if (!scope) return null

  markDraftPreviewActive()
  const payload = resolved.payload !== undefined ? rewriteDraftMediaUrls(resolved.payload) : undefined

  if (scope === 'SITE' && payload && typeof payload === 'object') {
    liveOverrides.SITE = payload as Record<string, any>
  } else if (scope === 'NAVIGATION' && payload && typeof payload === 'object') {
    liveOverrides.NAVIGATION = payload as Record<string, any>
  } else if (scope === 'HOME' && payload && typeof payload === 'object') {
    liveOverrides.HOME = payload as Record<string, any>
  } else if (scope === 'SERVICE_PAGE' && typeof resolved.slug === 'string' && resolved.slug) {
    liveOverrides.SERVICE_PAGES[resolved.slug] =
      payload && typeof payload === 'object' ? (payload as Record<string, any>) : null
  } else if (scope === 'ABOUT' && payload && typeof payload === 'object') {
    liveOverrides.ABOUT = payload as Record<string, any>
  } else if (scope === 'CONTACT' && payload && typeof payload === 'object') {
    liveOverrides.CONTACT = payload as Record<string, any>
  } else if (scope === 'PRIVACY' && payload && typeof payload === 'object') {
    liveOverrides.PRIVACY = payload as Record<string, any>
  } else if (scope === 'CONTENT' && payload && typeof payload === 'object') {
    const p = payload as Record<string, any>
    const cid = String(resolved.contentId || resolved.id || p.id || 'draft-new')
    liveOverrides.CONTENTS[cid] = {
      contentType: String(resolved.contentType || p.contentType || 'PRODUCT'),
      data: {
        ...p,
        id: cid,
        cover: previewMediaRef(p.coverMediaId, p.coverAlt || p.title, null, p.coverMediaType),
        hero: previewMediaRef(p.heroMediaId, p.title, null, p.heroMediaType),
        logo: previewMediaRef(p.logoMediaId, p.customerName || p.logoAlt || p.title, null, p.logoMediaType),
      },
    }
  } else if (scope === 'CUSTOMER_ITEM' && payload && typeof payload === 'object') {
    const p = payload as Record<string, any>
    const logoMediaId = p.logoMediaId
    liveOverrides.CUSTOMER_ITEM = {
      id: String(resolved.contentId || resolved.id || p.id || 'draft-new'),
      title: String(p.title || ''),
      logoUrl: logoMediaId ? `/api/admin/media/${logoMediaId}/file` : '',
      logoAlt: String(p.logoAlt || p.title || ''),
    }
  } else {
    return null
  }

  for (const listener of scopeListeners) {
    try {
      listener(scope)
    } catch {
      // ignore
    }
  }
  return scope
}

export function onLivePreviewScopeChange(fn: (scope: LiveScope) => void): () => void {
  scopeListeners.add(fn)
  return () => scopeListeners.delete(fn)
}

export function resolvePreviewLink(link: any): {
  type: 'NONE' | 'PAGE' | 'CONTENT' | 'EXTERNAL' | 'ANCHOR' | 'CONSULT'
  url?: string
  newWindow?: boolean
} | null {
  if (!link || typeof link !== 'object') return null
  const t = String(link.type || 'NONE')
  if (t === 'NONE') return { type: 'NONE' }
  if (t === 'CONSULT') return { type: 'CONSULT' }
  if (t === 'EXTERNAL') {
    return {
      type: 'EXTERNAL',
      url: String(link.url || ''),
      newWindow: Boolean(link.newWindow),
    }
  }
  if (t === 'ANCHOR') {
    const a = String(link.anchorCode || '')
    const anchorMap: Record<string, string> = {
      CONSULT_FORM: '/contact#consult-form',
      HOME_SERVICES: '/#home-services',
      HOME_CASES: '/#home-cases',
      ABOUT_MILESTONES: '/about#about-milestones',
    }
    return { type: 'ANCHOR', url: anchorMap[a] || '/' }
  }
  if (t === 'CONTENT') {
    const ct = String(link.contentType || '').toUpperCase()
    const cid = String(link.contentId || '')
    const slugMap: Record<string, string> = {
      PRODUCT: 'products',
      SOLUTION: 'solutions',
      CASE: 'cases',
      NEWS: 'news',
    }
    const slug = slugMap[ct] || 'products'
    return { type: 'CONTENT', url: cid ? `/${slug}/${cid}` : `/${slug}` }
  }
  if (t === 'PAGE') {
    const code = String(link.pageCode || 'HOME')
    const pageMap: Record<string, string> = {
      HOME: '/',
      PRODUCTS: '/products',
      SOLUTIONS: '/solutions',
      CASES: '/cases',
      NEWS: '/news',
      ABOUT: '/about',
      CONTACT: '/contact',
      PRIVACY: '/privacy',
      SERVICE_SUPPLY_CHAIN: '/services/supply-chain',
      SERVICE_TOP_DESIGN: '/services/top-design',
      SERVICE_PAPERLESS: '/services/paperless',
      SERVICE_VISUAL: '/services/visual',
      SERVICE_IOT_SENSING: '/services/iot-sensing',
      SERVICE_IN_TRANSIT: '/services/in-transit-tracking',
      SERVICE_DIGITIZATION: '/services/digitization',
      SERVICE_ENERGY: '/services/energy-monitoring',
      SERVICE_DATA_DECISION: '/services/data-decision',
    }
    return { type: 'PAGE', url: pageMap[code] || '/' }
  }
  return null
}

export function previewMediaRef(mediaId: unknown, alt?: string, existing?: any, mediaType?: string) {
  if (mediaId !== null && mediaId !== undefined && String(mediaId).trim() !== '') {
    const idStr = String(mediaId).trim()
    return {
      id: idStr,
      url: `/api/admin/media/${idStr}/file`,
      type:
        mediaType === 'VIDEO'
          ? 'VIDEO'
          : mediaType === 'IMAGE'
            ? 'IMAGE'
            : (existing && String(existing.id) === idStr ? existing.type : undefined) || 'IMAGE',
      alt: alt || existing?.alt || '',
    }
  }
  return null
}
