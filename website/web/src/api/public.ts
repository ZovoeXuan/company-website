/**
 * 公开内容数据源。全部走后端 `/api/public/*`，并在草稿预演态下支持
 * 同屏编辑面板通过 `CMS_LIVE_PREVIEW_STATE` 推送的未保存表单实时叠加渲染。
 */
import { ApiError, apiGet, apiPost } from './http'
import { isDraftPreviewMode, rewriteDraftMediaUrls } from '@/composables/previewMode'
import {
  liveBaseCache,
  liveOverrides,
  previewMediaRef,
  resolvePreviewLink,
} from '@/composables/livePreviewBridge'
import type {
  AboutPage,
  CaseDetail,
  CaseSummary,
  ContactPage,
  HomeCard,
  HomeCustomer,
  HomeNewsItem,
  HomeView,
  LeadSubmitPayload,
  LeadSubmitResult,
  NavItem,
  NewsDetail,
  NewsSummary,
  PageResult,
  PrivacyPage,
  ProductDetail,
  ProductSummary,
  PublicVersionInfo,
  SiteConfig,
  SolutionDetail,
  SolutionSummary,
} from '@/data/types'

export type VersionPollResult =
  | { status: 304; etag: string | null }
  | { status: 200; etag: string | null; data: PublicVersionInfo }

export async function getPublicVersion(ifNoneMatch?: string | null): Promise<VersionPollResult> {
  const base = import.meta.env.VITE_API_BASE ?? ''
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (ifNoneMatch) headers['If-None-Match'] = ifNoneMatch
  const response = await fetch(`${base}/api/public/version`, {
    method: 'GET',
    credentials: 'include',
    headers,
    cache: 'no-store',
  })
  const nextEtag = response.headers.get('ETag') ?? ifNoneMatch ?? null
  if (response.status === 304) {
    return { status: 304, etag: nextEtag }
  }
  const text = await response.text()
  const body = text ? JSON.parse(text) : null
  if (!response.ok || body?.code !== 'OK' || !body?.data) {
    throw new Error(body?.message ?? `Version check failed (${response.status})`)
  }
  return { status: 200, etag: nextEtag, data: body.data as PublicVersionInfo }
}

async function previewGet<T>(
  previewPath: string,
  publicPath: string,
  cacheKey?: string,
): Promise<T> {
  if (isDraftPreviewMode()) {
    if (cacheKey && liveBaseCache.has(cacheKey)) {
      return structuredClone(liveBaseCache.get(cacheKey)) as T
    }
    try {
      const draftData = rewriteDraftMediaUrls(await apiGet<T>(previewPath))
      if (cacheKey) liveBaseCache.set(cacheKey, structuredClone(draftData))
      return draftData
    } catch (err) {
      if (err instanceof ApiError && (err.status === 401 || err.status === 403 || err.status === 404)) {
        const pubData = await apiGet<T>(publicPath)
        if (cacheKey) liveBaseCache.set(cacheKey, structuredClone(pubData))
        return pubData
      }
      throw err
    }
  }
  return apiGet<T>(publicPath)
}

function mapAdminNavNode(node: any): NavItem | null {
  if (!node || node.enabled === false || !String(node.label || '').trim()) return null
  const resolved = resolvePreviewLink(node.link)
  const children = Array.isArray(node.children)
    ? node.children.map(mapAdminNavNode).filter((c: NavItem | null): c is NavItem => Boolean(c))
    : undefined
  return {
    label: String(node.label).trim(),
    path: resolved?.type === 'EXTERNAL' ? '' : resolved?.url || '',
    url: resolved?.type === 'EXTERNAL' ? resolved.url : undefined,
    linkType: resolved?.type === 'EXTERNAL' ? 'URL' : resolved?.type,
    newWindow: resolved?.newWindow,
    children: children && children.length > 0 ? children : undefined,
  }
}

export async function getSite(): Promise<SiteConfig> {
  const base = await previewGet<SiteConfig>(
    '/api/admin/preview/site-config',
    '/api/public/site-config',
    'SITE_BASE',
  )
  if (!isDraftPreviewMode()) return base

  const result: SiteConfig = structuredClone(base)
  const siteOv = liveOverrides.SITE
  if (siteOv) {
    if (siteOv.siteName !== undefined) result.siteName = String(siteOv.siteName)
    if (siteOv.slogan !== undefined) result.slogan = String(siteOv.slogan)
    if (siteOv.logoAlt !== undefined) result.logoAlt = String(siteOv.logoAlt)
    if (siteOv.logoMediaId) result.logoUrl = `/api/admin/media/${siteOv.logoMediaId}/file`
    else if (siteOv.logoMediaId === '' || siteOv.logoMediaId === null) result.logoUrl = ''
    if (siteOv.faviconMediaId) result.faviconUrl = `/api/admin/media/${siteOv.faviconMediaId}/file`
    if (siteOv.defaultSeo) {
      result.defaultSeo = {
        title: String(siteOv.defaultSeo.title || result.defaultSeo?.title || ''),
        description: String(siteOv.defaultSeo.description || result.defaultSeo?.description || ''),
      }
    }
    result.footer = {
      copyright: String(siteOv.copyrightText ?? result.footer?.copyright ?? ''),
      icp: String(siteOv.icpText ?? siteOv.icpNumber ?? result.footer?.icp ?? ''),
      icpUrl: String(siteOv.icpUrl ?? result.footer?.icpUrl ?? ''),
      policeText: String(siteOv.policeText ?? siteOv.policeNumber ?? result.footer?.policeText ?? ''),
      policeUrl: String(siteOv.policeUrl ?? result.footer?.policeUrl ?? ''),
      groups: Array.isArray(siteOv.footerGroups)
        ? siteOv.footerGroups.map((g: any) => ({
            title: String(g.title || ''),
            links: (g.links || [])
              .map((l: any) => {
                const r = resolvePreviewLink(l.link)
                return {
                  label: String(l.label || ''),
                  path: r?.type === 'EXTERNAL' ? '' : r?.url || '',
                  url: r?.type === 'EXTERNAL' ? r.url : undefined,
                  linkType: r?.type === 'EXTERNAL' ? 'URL' : r?.type,
                  newWindow: r?.newWindow,
                }
              })
              .filter((l: NavItem) => Boolean(l.label)),
          }))
        : (result.footer?.groups ?? []),
      links: result.footer?.links ?? [],
      qrCodes: Array.isArray(siteOv.qrCodes)
        ? siteOv.qrCodes.map((q: any) => ({
            label: String(q.label || ''),
            imageUrl: q.mediaId
              ? `/api/admin/media/${q.mediaId}/file`
              : q.imageUrl || null,
          }))
        : (result.footer?.qrCodes ?? []),
    }
    if (Array.isArray(siteOv.contactEmails)) {
      result.contactEmails = siteOv.contactEmails
    }
    if (siteOv.pageHeroes) {
      result.pageHeroes = siteOv.pageHeroes
    }
    if (siteOv.productsPage) {
      result.productsPage = siteOv.productsPage
    }
    if (Array.isArray(siteOv.customerStories)) {
      result.customerStories = siteOv.customerStories.map((st: any, i: number) => ({
        id: st.id || `live-story-${i}`,
        caseId: st.caseId ? String(st.caseId) : '',
        quote: String(st.quote || ''),
        author: String(st.author || ''),
        company: String(st.company || ''),
        logoText: String(st.logoText || st.company || ''),
        coverUrl: st.coverMediaId
          ? `/api/admin/media/${st.coverMediaId}/file`
          : String(st.coverUrl || ''),
        videoUrl: String(st.videoUrl || ''),
      }))
    }
  }

  const navOv = liveOverrides.NAVIGATION
  if (navOv) {
    if (Array.isArray(navOv.items)) {
      result.nav = navOv.items
        .map(mapAdminNavNode)
        .filter((n: NavItem | null): n is NavItem => Boolean(n))
    }
    if (Array.isArray(navOv.megaColumns)) {
      result.megaColumns = navOv.megaColumns
    }
    if (navOv.megaCta) {
      result.megaCta = navOv.megaCta
    }
  }

  const contactOv = liveOverrides.CONTACT
  if (contactOv) {
    result.contact = {
      ...(result.contact ?? { phone: '', email: '', address: '', hours: '' }),
      companyName: contactOv.companyName ?? result.contact?.companyName,
      phone: String(contactOv.phone ?? result.contact?.phone ?? ''),
      email: String(contactOv.email ?? result.contact?.email ?? ''),
      address: String(contactOv.address ?? result.contact?.address ?? ''),
      hours: String(contactOv.serviceHours ?? result.contact?.hours ?? ''),
      serviceHours: String(contactOv.serviceHours ?? result.contact?.serviceHours ?? ''),
      mapUrl: contactOv.mapUrl ?? result.contact?.mapUrl,
      qrLabel: contactOv.qrLabel ?? result.contact?.qrLabel,
      qrImageUrl: contactOv.qrMediaId
        ? `/api/admin/media/${contactOv.qrMediaId}/file`
        : result.contact?.qrImageUrl,
      smsVerifyEnabled:
        contactOv.smsVerifyEnabled !== undefined
          ? Boolean(contactOv.smsVerifyEnabled)
          : result.contact?.smsVerifyEnabled,
      formTitle: contactOv.formTitle ?? result.contact?.formTitle,
      successText: contactOv.successText ?? result.contact?.successText,
    }
    if (contactOv.formEnabled !== undefined) {
      result.formEnabled = Boolean(contactOv.formEnabled)
    }
  }

  return result
}

async function getLiveCasesLookup(): Promise<Map<string, HomeCard>> {
  const key = 'LIVE_CASES_LOOKUP'
  if (liveBaseCache.has(key)) {
    return liveBaseCache.get(key) as Map<string, HomeCard>
  }
  const map = new Map<string, HomeCard>()
  try {
    const res = rewriteDraftMediaUrls(
      await apiGet<PageResult<CaseSummary>>('/api/public/cases?page=1&pageSize=50'),
    )
    for (const c of res?.items ?? []) {
      map.set(String(c.id), {
        id: String(c.id),
        contentType: 'CASE',
        title: c.title,
        summary: c.summary || '',
        cover: c.cover ?? null,
        logo: c.logo ?? null,
        url: `/cases/${c.id}`,
        customerName: c.customerName,
        industry: c.industry,
        quoteText: c.quoteText,
        quoteAuthor: c.quoteAuthor,
        outcomes: c.outcomes,
      })
    }
    liveBaseCache.set(key, map)
  } catch {
    // ignore lookup failure in preview
  }
  return map
}

async function getLiveNewsLookup(): Promise<Map<string, HomeNewsItem>> {
  const key = 'LIVE_NEWS_LOOKUP'
  if (liveBaseCache.has(key)) {
    return liveBaseCache.get(key) as Map<string, HomeNewsItem>
  }
  const map = new Map<string, HomeNewsItem>()
  try {
    const res = rewriteDraftMediaUrls(
      await apiGet<PageResult<NewsSummary>>('/api/public/news?page=1&pageSize=50'),
    )
    for (const n of res?.items ?? []) {
      map.set(String(n.id), {
        id: String(n.id),
        title: n.title,
        summary: n.summary || '',
        displayTime: n.displayTime || '',
        url: `/news/${n.id}`,
        cover: n.cover ?? null,
      })
    }
    liveBaseCache.set(key, map)
  } catch {
    // ignore lookup failure in preview
  }
  return map
}

const SERVICE_PAGE_CODE_MAP: Record<string, string> = {
  HOME: '/',
  PRODUCTS: '/products',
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

function resolveHomeServiceLink(link: any) {
  if (!link || typeof link !== 'object') return null
  if (String(link.type || '').toUpperCase() === 'PAGE') {
    const code = String(link.pageCode || '').trim()
    if (code && code in SERVICE_PAGE_CODE_MAP) {
      return { type: 'PAGE' as const, url: SERVICE_PAGE_CODE_MAP[code] }
    }
    if (typeof link.url === 'string' && link.url.trim()) {
      return { type: 'PAGE' as const, url: link.url.trim() }
    }
  }
  return resolvePreviewLink(link)
}

async function getLiveCustomersLookup(): Promise<Map<string, HomeCustomer>> {
  const key = 'LIVE_CUSTOMERS_LOOKUP'
  if (liveBaseCache.has(key)) {
    return liveBaseCache.get(key) as Map<string, HomeCustomer>
  }
  const map = new Map<string, HomeCustomer>()
  try {
    const res = await apiGet<
      PageResult<{ id: string; title?: string; coverMediaId?: string | null }>
    >('/api/admin/contents?contentType=CUSTOMER&page=1&pageSize=50')
    for (const c of res?.items ?? []) {
      const id = String(c.id)
      const mediaId = c.coverMediaId ? String(c.coverMediaId) : ''
      const rawTitle = (c.title || '').trim()
      const cleanName = /^客户标识\s*#\d+$/.test(rawTitle) ? '' : rawTitle
      map.set(id, {
        id,
        name: cleanName,
        url: null,
        logo: {
          id: mediaId || id,
          url: mediaId ? `/api/admin/media/${mediaId}/file` : '',
          type: 'IMAGE',
          alt: cleanName || '客户标识',
          width: 200,
          height: 80,
        },
      })
    }
    liveBaseCache.set(key, map)
  } catch {
    // ignore lookup failure in preview
  }
  return map
}

export async function getHome(): Promise<HomeView> {
  const base = await previewGet<HomeView>('/api/admin/preview/home', '/api/public/home', 'HOME_BASE')
  if (!isDraftPreviewMode()) return base

  const result: HomeView = structuredClone(base)
  const homeOv = liveOverrides.HOME
  if (homeOv) {
    if (Array.isArray(homeOv.hero?.items)) {
      result.hero = {
        items: homeOv.hero.items
          .filter((s: any) => s && s.enabled !== false)
          .map((s: any, idx: number) => ({
            key: s.key || `live-hero-${idx}`,
            title: String(s.title || ''),
            subtitle: String(s.subtitle || ''),
            theme: s.theme === 'light' ? 'light' : 'dark',
            titleColor: s.titleColor || undefined,
            subtitleColor: s.subtitleColor || undefined,
            kickerColor: s.kickerColor || undefined,
            buttonBgColor: s.buttonBgColor || undefined,
            buttonTextColor: s.buttonTextColor || undefined,
            kicker: s.kicker || undefined,
            badgeText: s.badgeText || undefined,
            desktopImage: previewMediaRef(
              s.desktopMediaId,
              s.imageAlt || s.title,
              base.hero?.items?.[idx]?.desktopImage,
              s.desktopMediaType,
            ),
            mobileImage: previewMediaRef(
              s.mobileMediaId,
              s.imageAlt || s.title,
              base.hero?.items?.[idx]?.mobileImage,
              s.mobileMediaType,
            ),
            buttonText: s.buttonText || '',
            link: resolvePreviewLink(s.link),
          })),
      }
    }
    if (homeOv.services && result.services) {
      result.services = {
        ...result.services,
        title: String(homeOv.services.title ?? result.services.title ?? ''),
        subtitle: String(homeOv.services.subtitle ?? result.services.subtitle ?? ''),
        groups:
          homeOv.services.enabled === false
            ? []
            : (homeOv.services.groups ?? []).map((g: any, idx: number) => {
                const origGroup = base.services?.groups?.[idx]
                return {
                  key: g.key || `live-svc-${idx}`,
                  title: String(g.title || ''),
                  tag: g.tag || undefined,
                  description: String(g.description || ''),
                  layout: g.layout || 'auto',
                  image: previewMediaRef(g.imageMediaId, g.title, origGroup?.image, g.imageMediaType),
                  moreLink: resolveHomeServiceLink(g.moreLink) ?? origGroup?.moreLink ?? null,
                  link: resolveHomeServiceLink(g.moreLink) ?? origGroup?.moreLink ?? null,
                  items: origGroup?.items ?? [],
                }
              }),
      }
    }
    if (homeOv.features) {
      result.features = {
        enabled: homeOv.features.enabled !== false,
        items:
          homeOv.features.enabled === false
            ? []
            : (homeOv.features.items ?? []).map((f: any, idx: number) => ({
                key: f.key || `live-feat-${idx}`,
                title: String(f.title || ''),
                description: String(f.description || ''),
                buttonText: String(f.buttonText || '了解更多'),
                imageUrl: f.imageMediaId
                  ? `/api/admin/media/${f.imageMediaId}/file`
                  : f.imageUrl != null
            ? String(f.imageUrl)
            : '/images/hm2-slide-1.jpg',
                link: resolvePreviewLink(f.link),
              })),
      }
    }
    if (homeOv.cases && result.cases) {
      const caseList = result.cases.items || []
      const existingById = new Map(caseList.map((c) => [String(c.id), c]))
      let selected = caseList
      if (Array.isArray(homeOv.cases.contentIds)) {
        const ids = (homeOv.cases.contentIds as unknown[]).map((cid) => String(cid))
        const hasMissing = ids.some((cid) => !existingById.has(cid))
        const lookup = hasMissing ? await getLiveCasesLookup() : null
        selected = ids
          .map((cid) => existingById.get(cid) ?? lookup?.get(cid))
          .filter((x): x is HomeCard => Boolean(x))
      }
      result.cases = {
        ...result.cases,
        title: String(homeOv.cases.title ?? result.cases.title ?? ''),
        subtitle: String(homeOv.cases.subtitle ?? result.cases.subtitle ?? ''),
        items: homeOv.cases.enabled === false ? [] : selected.length > 0 ? selected : caseList,
      }
    }
    if (homeOv.customers && result.customers) {
      const customerList = result.customers.items || []
      const existingById = new Map(customerList.map((c) => [String(c.id), c]))
      let selected = customerList
      if (Array.isArray(homeOv.customers.contentIds)) {
        const ids = (homeOv.customers.contentIds as unknown[]).map((cid) => String(cid))
        const hasMissing = ids.some((cid) => !existingById.has(cid))
        const lookup = hasMissing ? await getLiveCustomersLookup() : null
        const prioritized = ids
          .map((cid) => existingById.get(cid) ?? lookup?.get(cid))
          .filter((x): x is HomeCustomer => Boolean(x))
        const seen = new Set(prioritized.map((c) => String(c.id)))
        const remaining = customerList.filter((c) => !seen.has(String(c.id)))
        selected = [...prioritized, ...remaining]
      }
      result.customers = {
        ...result.customers,
        title: String(homeOv.customers.title ?? result.customers.title ?? ''),
        subtitle: String(homeOv.customers.subtitle ?? result.customers.subtitle ?? ''),
        marqueeEnabled:
          homeOv.customers.marqueeEnabled !== undefined
            ? Boolean(homeOv.customers.marqueeEnabled)
            : Boolean(result.customers.marqueeEnabled),
        marqueeSpeed:
          typeof homeOv.customers.marqueeSpeed === 'number'
            ? Math.max(1, Math.min(10, homeOv.customers.marqueeSpeed))
            : (result.customers.marqueeSpeed ?? 5),
        items:
          homeOv.customers.enabled === false ? [] : selected.length > 0 ? selected : customerList,
      }
    }
    if (homeOv.news && result.news) {
      const newsList = result.news.items || []
      const existingById = new Map(newsList.map((n) => [String(n.id), n]))
      let selected = newsList
      if (homeOv.news.mode === 'SELECTED' && Array.isArray(homeOv.news.contentIds)) {
        const ids = (homeOv.news.contentIds as unknown[]).map((cid) => String(cid))
        const hasMissing = ids.some((cid) => !existingById.has(cid))
        const lookup = hasMissing ? await getLiveNewsLookup() : null
        selected = ids
          .map((cid) => existingById.get(cid) ?? lookup?.get(cid))
          .filter((x): x is HomeNewsItem => Boolean(x))
      }
      result.news = {
        ...result.news,
        title: String(homeOv.news.title ?? result.news.title ?? ''),
        subtitle: String(homeOv.news.subtitle ?? result.news.subtitle ?? ''),
        items: homeOv.news.enabled === false ? [] : selected.length > 0 ? selected : newsList,
      }
    }
  }

  if (liveOverrides.CUSTOMER_ITEM && result.customers) {
    const cust = liveOverrides.CUSTOMER_ITEM
    const items = [...(result.customers.items || [])]
    const idx = items.findIndex((it) => String(it.id) === cust.id)
    const fallbackLogo = items[idx]?.logo
    const entry = {
      id: cust.id,
      name: (cust.title ?? '').trim(),
      url: (cust as { websiteUrl?: string | null }).websiteUrl ?? items[idx]?.url ?? null,
      logo: {
        id: cust.id,
        url: cust.logoUrl !== undefined ? cust.logoUrl : (fallbackLogo?.url || ''),
        type: 'IMAGE' as const,
        alt: cust.logoAlt || cust.title || '客户标识',
        width: fallbackLogo?.width ?? 200,
        height: fallbackLogo?.height ?? 80,
      },
    }
    if (idx >= 0) items[idx] = entry
    else items.unshift(entry)
    result.customers = { ...result.customers, items }
  }

  return result
}

export function getProductCategories(): Promise<Array<{ id: string; name: string }>> {
  return apiGet('/api/public/categories?type=PRODUCT')
}

export async function getProducts(params: {
  page?: number
  pageSize?: number
  categoryId?: string | null
  keyword?: string
}): Promise<PageResult<ProductSummary>> {
  const query = new URLSearchParams({
    page: String(params.page ?? 1),
    pageSize: String(params.pageSize ?? 9),
  })
  if (params.categoryId) query.set('categoryId', params.categoryId)
  if (params.keyword) query.set('keyword', params.keyword)
  const result = await apiGet<PageResult<ProductSummary>>(`/api/public/products?${query.toString()}`)
  if (!isDraftPreviewMode()) return result

  const items = Array.isArray(result?.items) ? [...result.items] : []
  for (const [cid, ov] of Object.entries(liveOverrides.CONTENTS)) {
    if (!ov || String(ov.contentType).toUpperCase() !== 'PRODUCT') continue
    const idx = items.findIndex((it) => String(it.id) === cid)
    const merged = mergeContentLive<ProductSummary>((idx >= 0 ? items[idx] : null) as ProductSummary | null, cid)
    if (!merged) continue
    if (idx >= 0) items[idx] = merged
    else items.unshift(merged)
  }
  return { ...result, items }
}

function mergeContentLive<T extends Record<string, any>>(
  base: T | null,
  id: string,
): T | null {
  const ov = liveOverrides.CONTENTS[id]
  if (!ov) return base
  const p = ov.data
  const cover = previewMediaRef(p.coverMediaId, p.coverAlt || p.title, base?.cover, p.coverMediaType)
  const hero = previewMediaRef(
    p.heroMediaId || p.coverMediaId,
    p.coverAlt || p.title,
    base?.hero,
    p.heroMediaId ? p.heroMediaType : p.coverMediaType,
  )
  const logo = previewMediaRef(
    p.logoMediaId,
    p.customerName || p.logoAlt || p.title,
    base?.logo,
    p.logoMediaType,
  )
  return {
    ...(base ?? {}),
    id,
    title: String(p.title || base?.title || '未命名内容'),
    summary: String(p.summary ?? base?.summary ?? ''),
    cover,
    hero,
    logo,
    coverAlt: String(p.coverAlt || p.title || base?.coverAlt || ''),
    bodyHtml: String(p.bodyHtml ?? base?.bodyHtml ?? ''),
    seo: {
      title: String(p.seoTitle || p.title || base?.seo?.title || ''),
      description: String(p.seoDescription || p.summary || base?.seo?.description || ''),
    },
    industry: p.industry !== undefined ? String(p.industry) : base?.industry,
    customerName: p.customerName !== undefined ? String(p.customerName) : base?.customerName,
    quoteText: p.quoteText !== undefined ? String(p.quoteText) : base?.quoteText,
    quoteAuthor: p.quoteAuthor !== undefined ? String(p.quoteAuthor) : base?.quoteAuthor,
    author: p.author !== undefined ? String(p.author) : base?.author,
    displayTime: p.displayTime !== undefined ? String(p.displayTime) : base?.displayTime,
    sourceName: p.sourceName !== undefined ? String(p.sourceName) : base?.sourceName,
    sourceUrl: p.sourceUrl !== undefined ? String(p.sourceUrl) : base?.sourceUrl,
    features: Array.isArray(p.features) ? p.features : base?.features,
    effectMetrics: Array.isArray(p.effectMetrics) ? p.effectMetrics : base?.effectMetrics,
    roleTabs: Array.isArray(p.roleTabs) ? p.roleTabs : base?.roleTabs,
    terminalTools: Array.isArray(p.terminalTools) ? p.terminalTools : base?.terminalTools,
    pains: Array.isArray(p.pains) ? p.pains : base?.pains,
    benefits: Array.isArray(p.benefits) ? p.benefits : base?.benefits,
    outcomes: Array.isArray(p.outcomes) ? p.outcomes : base?.outcomes,
  } as unknown as T
}

export async function getProduct(id: string): Promise<ProductDetail> {
  if (isDraftPreviewMode() && id === 'draft-new') {
    if (liveOverrides.CONTENTS[id]) return mergeContentLive<ProductDetail>(null, id)!
    return {
      id: 'draft-new',
      categoryId: null,
      categoryName: null,
      title: '新建产品草稿',
      summary: '请在左侧填写产品内容，右侧将实时同步预览效果',
      cover: null,
      hero: null,
      coverAlt: '新建产品',
      bodyHtml: '<p>暂无正文内容</p>',
      seo: { title: '新建产品草稿', description: '' },
      features: [],
      hardwareModules: [],
      effectMetrics: [],
      roleTabs: [],
      terminalTools: [],
      relatedSolutions: [],
      relatedCases: [],
    } as ProductDetail
  }
  const base = await previewGet<ProductDetail>(
    `/api/admin/preview/contents/${encodeURIComponent(id)}`,
    `/api/public/products/${encodeURIComponent(id)}`,
    `CONTENT_${id}`,
  )
  return isDraftPreviewMode() ? mergeContentLive(base, id)! : base
}

export function getSolutionCategories(): Promise<Array<{ id: string; name: string }>> {
  return apiGet('/api/public/categories?type=SOLUTION')
}

export function getSolutions(params: {
  page?: number
  pageSize?: number
  categoryId?: string | null
  keyword?: string
}): Promise<PageResult<SolutionSummary>> {
  const query = new URLSearchParams({
    page: String(params.page ?? 1),
    pageSize: String(params.pageSize ?? 9),
  })
  if (params.categoryId) query.set('categoryId', params.categoryId)
  if (params.keyword) query.set('keyword', params.keyword)
  return apiGet(`/api/public/solutions?${query.toString()}`)
}

export async function getSolution(id: string): Promise<SolutionDetail> {
  if (isDraftPreviewMode() && id === 'draft-new') {
    if (liveOverrides.CONTENTS[id]) return mergeContentLive<SolutionDetail>(null, id)!
    return {
      id: 'draft-new',
      categoryId: null,
      categoryName: null,
      title: '新建解决方案草稿',
      summary: '请在左侧填写方案内容，右侧将实时同步预览效果',
      cover: null,
      hero: null,
      coverAlt: '新建方案',
      industry: '',
      bodyHtml: '<p>暂无正文内容</p>',
      seo: { title: '新建解决方案草稿', description: '' },
      pains: [],
      benefits: [],
      relatedProducts: [],
      relatedCases: [],
    } as SolutionDetail
  }
  const base = await previewGet<SolutionDetail>(
    `/api/admin/preview/contents/${encodeURIComponent(id)}`,
    `/api/public/solutions/${encodeURIComponent(id)}`,
    `CONTENT_${id}`,
  )
  return isDraftPreviewMode() ? mergeContentLive(base, id)! : base
}

export function getCaseCategories(): Promise<Array<{ id: string; name: string }>> {
  return apiGet('/api/public/categories?type=CASE')
}

export function getCases(params: {
  page?: number
  pageSize?: number
  categoryId?: string | null
  keyword?: string
}): Promise<PageResult<CaseSummary>> {
  const query = new URLSearchParams({
    page: String(params.page ?? 1),
    pageSize: String(params.pageSize ?? 9),
  })
  if (params.categoryId) query.set('categoryId', params.categoryId)
  if (params.keyword) query.set('keyword', params.keyword)
  return apiGet(`/api/public/cases?${query.toString()}`)
}

export async function getCase(id: string): Promise<CaseDetail> {
  if (isDraftPreviewMode() && id === 'draft-new') {
    if (liveOverrides.CONTENTS[id]) return mergeContentLive<CaseDetail>(null, id)!
    return {
      id: 'draft-new',
      categoryId: null,
      categoryName: null,
      title: '新建客户案例草稿',
      summary: '请在左侧填写案例内容，右侧将实时同步预览效果',
      cover: null,
      hero: null,
      coverAlt: '新建案例',
      customerName: '',
      industry: '',
      outcomes: [],
      quoteText: '',
      quoteAuthor: '',
      bodyHtml: '<p>暂无正文内容</p>',
      seo: { title: '新建客户案例草稿', description: '' },
      relatedProducts: [],
      relatedSolutions: [],
    } as CaseDetail
  }
  const base = await previewGet<CaseDetail>(
    `/api/admin/preview/contents/${encodeURIComponent(id)}`,
    `/api/public/cases/${encodeURIComponent(id)}`,
    `CONTENT_${id}`,
  )
  return isDraftPreviewMode() ? mergeContentLive(base, id)! : base
}

export function getNewsCategories(): Promise<Array<{ id: string; name: string }>> {
  return apiGet('/api/public/categories?type=NEWS')
}

export function getNews(params: {
  page?: number
  pageSize?: number
  categoryId?: string | null
  keyword?: string
}): Promise<PageResult<NewsSummary>> {
  const query = new URLSearchParams({
    page: String(params.page ?? 1),
    pageSize: String(params.pageSize ?? 9),
  })
  if (params.categoryId) query.set('categoryId', params.categoryId)
  if (params.keyword) query.set('keyword', params.keyword)
  return apiGet(`/api/public/news?${query.toString()}`)
}

export async function getNewsDetail(id: string): Promise<NewsDetail> {
  if (isDraftPreviewMode() && id === 'draft-new') {
    if (liveOverrides.CONTENTS[id]) return mergeContentLive<NewsDetail>(null, id)!
    return {
      id: 'draft-new',
      categoryId: null,
      categoryName: null,
      title: '新建新闻资讯草稿',
      summary: '请在左侧填写新闻正文，右侧将实时同步预览效果',
      cover: null,
      coverAlt: '新建新闻',
      author: '',
      displayTime: '',
      sourceName: '',
      sourceUrl: '',
      bodyHtml: '<p>暂无正文内容</p>',
      seo: { title: '新建新闻资讯草稿', description: '' },
    } as NewsDetail
  }
  const base = await previewGet<NewsDetail>(
    `/api/admin/preview/contents/${encodeURIComponent(id)}`,
    `/api/public/news/${encodeURIComponent(id)}`,
    `CONTENT_${id}`,
  )
  return isDraftPreviewMode() ? mergeContentLive(base, id)! : base
}

export async function getAbout(): Promise<AboutPage> {
  const base = await getPage<AboutPage>('ABOUT')
  if (!isDraftPreviewMode() || !liveOverrides.ABOUT) return base
  const ov = liveOverrides.ABOUT
  return {
    ...base,
    title: String(ov.title ?? base.title ?? '关于我们'),
    heroTitle: ov.heroTitle !== undefined ? String(ov.heroTitle) : base.heroTitle,
    tabLabels: Array.isArray(ov.tabLabels) ? ov.tabLabels : base.tabLabels,
    introImage: ov.introImage !== undefined ? String(ov.introImage) : base.introImage,
    intro: ov.intro !== undefined ? String(ov.intro) : base.intro,
    vision: ov.vision !== undefined ? String(ov.vision) : base.vision,
    mission: ov.mission !== undefined ? String(ov.mission) : base.mission,
    values: Array.isArray(ov.values) ? ov.values : base.values,
    bodyHtml: ov.bodyHtml !== undefined ? String(ov.bodyHtml) : base.bodyHtml,
    milestonesImage: ov.milestonesImage !== undefined ? String(ov.milestonesImage) : base.milestonesImage,
    milestones: Array.isArray(ov.milestones) ? ov.milestones : base.milestones,
    qualifications: Array.isArray(ov.qualifications)
      ? ov.qualifications.map((q: any) => ({
          ...q,
          imageUrl: q.mediaId ? `/api/admin/media/${q.mediaId}/file` : q.imageUrl,
        }))
      : base.qualifications,
    certificates: Array.isArray(ov.certificates)
      ? ov.certificates.map((c: any) => ({
          ...c,
          imageUrl: c.mediaId ? `/api/admin/media/${c.mediaId}/file` : c.imageUrl,
        }))
      : base.certificates,
    offices: Array.isArray(ov.offices) ? ov.offices : base.offices,
    welfareTitle: ov.welfareTitle !== undefined ? String(ov.welfareTitle) : base.welfareTitle,
    welfareSubtitle:
      ov.welfareSubtitle !== undefined ? String(ov.welfareSubtitle) : base.welfareSubtitle,
    welfareItems: Array.isArray(ov.welfareItems) ? ov.welfareItems : base.welfareItems,
    recruitSloganTitle:
      ov.recruitSloganTitle !== undefined ? String(ov.recruitSloganTitle) : base.recruitSloganTitle,
    recruitSloganSubtitle:
      ov.recruitSloganSubtitle !== undefined
        ? String(ov.recruitSloganSubtitle)
        : base.recruitSloganSubtitle,
    hrEmail: ov.hrEmail !== undefined ? String(ov.hrEmail) : base.hrEmail,
    jobOpenings: Array.isArray(ov.jobOpenings) ? ov.jobOpenings : base.jobOpenings,
  }
}

export async function getPrivacy(): Promise<PrivacyPage> {
  const base = await getPage<PrivacyPage>('PRIVACY')
  if (!isDraftPreviewMode() || !liveOverrides.PRIVACY) return base
  return {
    ...base,
    title: String(liveOverrides.PRIVACY.title ?? base.title ?? '隐私说明'),
    updatedAt: String(liveOverrides.PRIVACY.updatedAt ?? base.updatedAt ?? ''),
    bodyHtml: String(liveOverrides.PRIVACY.bodyHtml ?? base.bodyHtml ?? ''),
  }
}

export async function getContactPage(): Promise<ContactPage> {
  const base = await getPage<ContactPage>('CONTACT')
  if (!isDraftPreviewMode() || !liveOverrides.CONTACT) return base
  const ov = liveOverrides.CONTACT
  return {
    ...base,
    title: String(ov.title ?? base.title ?? '联系我们'),
    companyName: String(ov.companyName ?? base.companyName ?? ''),
    description: String(ov.description ?? base.description ?? ''),
    formTitle: String(ov.formTitle ?? base.formTitle ?? ''),
    successText: String(ov.successText ?? base.successText ?? ''),
    formEnabled: ov.formEnabled !== undefined ? Boolean(ov.formEnabled) : base.formEnabled,
    smsVerifyEnabled:
      ov.smsVerifyEnabled !== undefined ? Boolean(ov.smsVerifyEnabled) : base.smsVerifyEnabled,
    phone: String(ov.phone ?? base.phone ?? ''),
    email: String(ov.email ?? base.email ?? ''),
    address: String(ov.address ?? base.address ?? ''),
    serviceHours: String(ov.serviceHours ?? base.serviceHours ?? ''),
    mapUrl: String(ov.mapUrl ?? base.mapUrl ?? ''),
    qrLabel: String(ov.qrLabel ?? base.qrLabel ?? ''),
    qrImageUrl: ov.qrMediaId ? `/api/admin/media/${ov.qrMediaId}/file` : base.qrImageUrl,
  }
}

export async function getServicePage(slug: string): Promise<{
  slug: string
  version: number | null
  content: Record<string, any> | null
}> {
  if (isDraftPreviewMode() && liveOverrides.SERVICE_PAGES && slug in liveOverrides.SERVICE_PAGES) {
    const cached = liveBaseCache.get(`SERVICE_${slug}`) as { version?: number | null } | undefined
    return {
      slug,
      version: cached?.version ?? 0,
      content: liveOverrides.SERVICE_PAGES[slug] ?? null,
    }
  }
  const safeSlug = encodeURIComponent(slug)
  try {
    const base = await previewGet<{
      slug: string
      version: number | null
      content: Record<string, any> | null
    }>(
      `/api/admin/preview/service-pages/${safeSlug}`,
      `/api/public/service-pages/${safeSlug}`,
      `SERVICE_${slug}`,
    )
    if (isDraftPreviewMode() && slug in liveOverrides.SERVICE_PAGES) {
      return {
        slug,
        version: base?.version ?? 0,
        content: liveOverrides.SERVICE_PAGES[slug] ?? null,
      }
    }
    return base
  } catch (err) {
    if (isDraftPreviewMode() && liveOverrides.SERVICE_PAGES && slug in liveOverrides.SERVICE_PAGES) {
      return {
        slug,
        version: 0,
        content: liveOverrides.SERVICE_PAGES[slug] ?? null,
      }
    }
    throw err
  }
}

/** 咨询提交。每次独立咨询使用一个 UUID 幂等键，失败重试沿用同一个键。 */
export function submitLead(
  payload: LeadSubmitPayload,
  idempotencyKey: string,
): Promise<LeadSubmitResult> {
  return apiPost<LeadSubmitResult>('/api/public/leads', payload, {
    'Idempotency-Key': idempotencyKey,
  })
}

/** 单页接口返回 {code, content}，这里统一拆开。 */
export interface SmsCodeResponse {
  sent: boolean
  expiresInSeconds: number
  cooldownSeconds: number
  devCode?: string
}

export function sendLeadSmsCode(phone: string): Promise<SmsCodeResponse> {
  return apiPost<SmsCodeResponse>('/api/public/leads/sms-code', { phone })
}

async function getPage<T>(code: string): Promise<T> {
  const safeCode = encodeURIComponent(code)
  const response = await previewGet<{ code?: string; key?: string; content: T }>(
    `/api/admin/preview/configs/${safeCode}`,
    `/api/public/pages/${safeCode}`,
    `PAGE_${code}`,
  )
  return response.content
}
