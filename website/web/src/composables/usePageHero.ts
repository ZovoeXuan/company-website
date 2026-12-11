import { onBeforeUnmount, ref } from 'vue'
import { getSite } from '@/api/public'
import { isDraftPreviewMode } from '@/composables/previewMode'
import type { PageHeroConfig, SiteConfig } from '@/data/types'

let cachedSitePromise: Promise<SiteConfig> | null = null
let inFlightForcePromise: Promise<SiteConfig> | null = null
let lastRefreshAt = 0
const siteListeners = new Set<(site: SiteConfig | null) => void>()

export async function getCachedSiteStrict(forceRefresh = false, bypassThrottle = false): Promise<SiteConfig> {
  const draft = isDraftPreviewMode()
  const effectiveBypass = bypassThrottle || draft
  if (forceRefresh || draft) {
    if (inFlightForcePromise && !effectiveBypass) return inFlightForcePromise
    if (!effectiveBypass && Date.now() - lastRefreshAt < 1000 && cachedSitePromise) {
      return cachedSitePromise
    }
    const req = getSite()
      .then((site) => {
        lastRefreshAt = Date.now()
        for (const listener of siteListeners) {
          listener(site)
        }
        return site
      })
      .catch((err) => {
        cachedSitePromise = null
        throw err
      })
      .finally(() => {
        inFlightForcePromise = null
      })
    cachedSitePromise = req
    inFlightForcePromise = req
    return req
  }

  if (!cachedSitePromise) {
    cachedSitePromise = getSite().catch((err) => {
      cachedSitePromise = null
      throw err
    })
  }
  return cachedSitePromise
}

export function getCachedSite(forceRefresh = false, bypassThrottle = false): Promise<SiteConfig | null> {
  return getCachedSiteStrict(forceRefresh, bypassThrottle).catch(() => null)
}

export async function refreshCachedSite(bypassThrottle = false): Promise<SiteConfig | null> {
  return getCachedSite(true, bypassThrottle)
}

export function usePageHero(pageKey: 'news' | 'cases' | 'products' | 'solutions') {
  const hero = ref<PageHeroConfig | null>(null)
  const site = ref<SiteConfig | null>(null)

  const applySite = (nextSite: SiteConfig | null) => {
    site.value = nextSite
    hero.value = nextSite?.pageHeroes?.[pageKey] ?? null
  }

  siteListeners.add(applySite)
  void getCachedSite().then(applySite)

  onBeforeUnmount(() => {
    siteListeners.delete(applySite)
  })

  return {
    hero,
    site,
    refreshHero: async (bypassThrottle = true) => {
      const refreshed = await refreshCachedSite(bypassThrottle)
      applySite(refreshed)
    },
  }
}
