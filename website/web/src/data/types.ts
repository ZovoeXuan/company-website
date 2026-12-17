// 对应源码路径: website/web/src/data/types.ts
/**
 * 与《公司官网后台及前后端联动开发文档》及《参考站核对.md》对齐的前端展示 DTO 类型定义。
 */

export interface MediaRef {
  id: string
  url: string
  alt: string
  width: number
  height: number
  type?: 'IMAGE' | 'VIDEO'
  durationMs?: number | null
}

export interface PageResult<T> {
  items: T[]
  page: number
  pageSize: number
  total: number
}

export interface NavItem {
  label: string
  path: string
  url?: string | null
  newWindow?: boolean
  linkType?: string | null
  children?: NavItem[]
}

export interface MegaSubItem {
  label: string
  path?: string
  tag?: string
  isVideo?: boolean
  videoUrl?: string
  videoTitle?: string
}

export interface MegaColumn {
  title: string
  url?: string
  items: MegaSubItem[]
}

export interface QrCodeItem {
  label: string
  imageUrl?: string | null
  mediaId?: string | number | null
}

export interface ContactEmailItem {
  email: string
  desc: string
}


export interface PageHeroConfig {
  title?: string
  subtitle?: string
  eyebrow?: string
  bgType?: 'default' | 'image' | 'video'
  bgImage?: string
  bgVideo?: string
  overlayOpacity?: number
}

export interface SiteCustomerStory {
  id?: string
  caseId?: string
  quote: string
  author: string
  company: string
  logoText?: string
  coverMediaId?: string | null
  coverUrl?: string
  videoUrl?: string
}

export interface PublicVersionInfo {
  siteConfigVersion: string
  homeVersion: string
  aboutVersion: string
  contentVersion: string
  publishedAt: string | null
}

export interface SiteConfig {
  siteConfigVersion?: string
  siteName: string
  slogan: string
  logoUrl?: string | null
  logoAlt?: string
  faviconUrl?: string | null
  defaultSeo?: { title: string; description: string }
  nav: NavItem[]
  megaColumns?: MegaColumn[]
  megaCta?: { text: string; linkText: string } | null
  contactEmails?: ContactEmailItem[]
  pageHeroes?: {
    news?: PageHeroConfig
    cases?: PageHeroConfig
    products?: PageHeroConfig
    solutions?: PageHeroConfig
  }
  productsPage?: {
    heroImage?: string
    badges?: Array<{ key?: string; label: string }>
    valueCards?: Array<{ key?: string; title: string; description: string }>
  }
  customerStories?: SiteCustomerStory[]
  contact: {
    companyName?: string
    formTitle?: string
    successText?: string
    phone: string
    email: string
    address: string
    hours: string
    serviceHours?: string
    mapUrl?: string
    qrImageUrl?: string
    qrLabel?: string
    smsVerifyEnabled?: boolean
  }
  footer: {
    copyright: string
    icp: string
    icpUrl?: string
    policeText?: string
    policeUrl?: string
    groups: Array<{ title: string; links: NavItem[] }>
    links: NavItem[]
    qrCodes?: QrCodeItem[]
  }
  formEnabled?: boolean
  privacyVersion?: number | null
}

export interface HomeLink {
  type: string
  url?: string
  newWindow?: boolean
  contentType?: string
  contentId?: string
}

export interface HomeBlock {
  enabled?: boolean
  title: string
  subtitle: string
}

export interface HomeHeroItem {
  key: string
  title: string
  subtitle: string
  theme?: 'dark' | 'light'
  titleColor?: string
  subtitleColor?: string
  kickerColor?: string
  buttonBgColor?: string
  buttonTextColor?: string
  kicker?: string
  badgeText?: string
  watermark?: string
  desktopImage: MediaRef | null
  mobileImage: MediaRef | null
  buttonText: string
  link: HomeLink | null
}

export interface HomeMetric {
  key: string
  displayValue: string
  unit: string
  label: string
  description: string
}

export interface HomeHotspotItem {
  label: string
  x: number
  y: number
  labelX: number
  labelY: number
  align?: 'left' | 'right'
  path?: string
  tag?: string
  description?: string
}

export interface HomeShowcaseSubItem {
  title: string
  prefix?: string
  path?: string
  sceneImage?: string
  callouts?: Array<{ label: string; x: number; y: number }>
}

export interface HomeShowcaseStage {
  key: string
  title: string
  description: string
  morePath?: string
  mode: 'RADAR' | 'PAYMENT' | 'SOLUTIONS'
  alertLabel?: string
  alertBaseValue?: number
  alertUnit?: string
  paymentTitle?: string
  paymentSubtitle?: string
  paymentAmount?: string
  subItems: HomeShowcaseSubItem[]
}

export interface HomeCard {
  id: string
  contentType?: string
  title: string
  summary: string
  cover: MediaRef | null
  logo?: MediaRef | null
  url: string
  customerName?: string
  industry?: string
  quoteText?: string
  quoteAuthor?: string
  outcomes?: Array<{ displayValue: string; label: string }>
}

export interface HomeServiceGroup {
  key: string
  title: string
  description: string
  tag?: string
  highlights?: string[]
  image: MediaRef | null
  moreLink: HomeLink | null
  items: HomeCard[]
  layout?: 'auto' | 'left' | 'right'
}

export interface HomeCustomer {
  id: string
  name: string
  logo: MediaRef
  url: string | null
}

export interface HomeNewsItem {
  id: string
  title: string
  summary: string
  displayTime: string
  url: string
  cover?: MediaRef | null
}

export interface HomeFeatureSlide {
  key: string
  title: string
  description: string
  buttonText: string
  image?: { id?: string; url: string; alt?: string } | null
  imageUrl?: string
  link?: HomeLink | null
  url?: string
}

export interface HomeView {
  version: number | null
  publishedAt: string | null
  sectionOrder?: string[]
  hero: { items: HomeHeroItem[] }
  metrics: (HomeBlock & {
    brandPrefix?: string
    centerImageUrl?: string
    hotspots?: HomeHotspotItem[]
    items: HomeMetric[]
  }) | null
  showcaseStages?: HomeShowcaseStage[]
  services: (HomeBlock & { groups: HomeServiceGroup[] }) | null
  features?: { enabled?: boolean; items: HomeFeatureSlide[] } | null
  cases: (HomeBlock & { items: HomeCard[]; moreUrl: string }) | null
  customers: (HomeBlock & {
    items: HomeCustomer[]
    marqueeEnabled?: boolean
    marqueeSpeed?: number
  }) | null
  news: (HomeBlock & { mode: string; items: HomeNewsItem[]; moreUrl: string }) | null
  consultation: { title: string; subtitle: string; buttonText: string; link: HomeLink } | null
  formEnabled?: boolean
}

export interface Category {
  id: string
  name: string
  sortOrder?: number
}

export interface SeoMeta {
  title?: string
  description?: string
}

export interface TitledItem {
  key?: string
  title: string
  description: string
  tag?: string
  icon?: MediaRef | null
  iconMediaId?: string | number | null
}

export interface OutcomeMetric {
  key?: string
  displayValue: string
  label: string
}

/** 《参考站核对.md》D1：产品详情按角色拆分价值项（司机端 / 安全员 / 车队长） */
export interface ProductRoleTab {
  role: string
  headline: string
  bullets: string[]
}

/** 《参考站核对.md》D1：产品详情端侧工具展示项（WEB + APP + 微信群） */
export interface ProductTerminalTool {
  name: string
  badge?: string
  description: string
}

export interface ContentSummary {
  id: string
  title: string
  summary: string
  cover: MediaRef | null
  logo?: MediaRef | null
  coverAlt?: string
  categoryId: string | null
  categoryName: string | null
  industry?: string
  customerName?: string
  quoteText?: string
  quoteAuthor?: string
  outcomes?: OutcomeMetric[]
  displayTime?: string
}

export interface ProductSummary extends ContentSummary {}

export interface ProductDetail extends ProductSummary {
  bodyHtml?: string
  seo?: SeoMeta
  hero?: MediaRef | null
  features?: TitledItem[]
  /** D1 扩展：硬件/核心感知模块（如 ADAS / DSM / BSD 三段图文） */
  hardwareModules?: TitledItem[]
  /** D1 扩展：算法与量化效果指标（如 事故率下降 17%） */
  effectMetrics?: OutcomeMetric[]
  /** D1 扩展：按角色拆分价值（如 司机端 / 安全员 / 车队长） */
  roleTabs?: ProductRoleTab[]
  /** D1 扩展：端侧工具矩阵（WEB + APP + 微信群） */
  terminalTools?: ProductTerminalTool[]
  relatedSolutions?: SolutionSummary[]
  relatedCases?: CaseSummary[]
}

export interface SolutionSummary extends ContentSummary {}

export interface SolutionDetail extends SolutionSummary {
  bodyHtml?: string
  seo?: SeoMeta
  hero?: MediaRef | null
  pains?: TitledItem[]
  benefits?: TitledItem[]
  relatedProducts?: ProductSummary[]
  relatedCases?: CaseSummary[]
}

export interface CaseSummary extends ContentSummary {
  quoteText?: string
  quoteAuthor?: string
  videoUrl?: string
}

export interface CaseDetail extends CaseSummary {
  bodyHtml?: string
  seo?: SeoMeta
  hero?: MediaRef | null
  quoteText?: string
  quoteAuthor?: string
  relatedProducts?: ProductSummary[]
  relatedSolutions?: SolutionSummary[]
}

export interface NewsSummary extends ContentSummary {}

export interface NewsDetail extends NewsSummary {
  bodyHtml?: string
  seo?: SeoMeta
  author?: string
  sourceName?: string
  sourceUrl?: string
  prev?: { id: string; title: string } | null
  next?: { id: string; title: string } | null
}

export interface AboutValueItem {
  title: string
  lines: string[]
}

export interface AboutOfficeItem {
  city: string
  phone: string
  address: string
  image?: string
  workplaceImage?: string
  mapX?: number
  mapY?: number
  landmark?: string
  riverLabel?: string
  roads?: string[]
}

export interface AboutCeoLetter {
  leftQuote: string
  title: string
  excerpt: string[]
  signature: string
  buttonText?: string
  fullParagraphs: string[]
  bgImage?: string
}

export interface AboutTeamMember {
  name: string
  role: string
  avatar?: string
  bio: string[]
}

export interface AboutResourceItem {
  category: '企业资料' | '客户视频' | '行业报告' | 'ESG' | string
  title: string
  cover?: string
  logoText?: string
  logoColor?: string
  url?: string
  isVideo?: boolean
}

export interface AboutStoryItem {
  quote: string
  author: string
  company: string
  logoText?: string
  cover?: string
  videoUrl?: string
}

export interface AboutQualificationItem {
  name: string
  description?: string
  mediaId?: string | number | null
  imageUrl?: string | null
}

export interface AboutCertificateItem {
  category: string
  title: string
  code: string
  mediaId?: string | number | null
  imageUrl?: string | null
}

export interface AboutWelfareItem {
  key: string
  title: string
  iconImage?: string
}

export interface AboutJobItem {
  key: string
  title: string
  icon?: string
  iconImage?: string
  duties: string[]
  requirements: string[]
  location: string
}

export type LeadSourcePosition = string
export type ContentType = 'PRODUCT' | 'SOLUTION' | 'CASE' | 'NEWS' | 'CUSTOMER' | string

export interface AboutPage {
  title?: string
  stats?: Array<{ displayValue?: string; value?: string | number; unit?: string; label: string }>
  showStories?: boolean
  storiesTitle?: string
  stories?: Array<{ title: string; tag?: string; date?: string; cover?: string; url?: string }>
  heroTitle?: string
  heroSubtitle?: string
  heroEyebrow?: string
  heroBgType?: 'default' | 'image' | 'video'
  heroBgImage?: string
  heroBgVideo?: string
  showHeroLogoMark?: boolean
  showIntro?: boolean
  showIntroImage?: boolean
  introImageMode?: 'none' | 'image' | 'radar' | 'auto'
  showCeoLetter?: boolean
  showQualifications?: boolean
  showMilestones?: boolean
  showOffices?: boolean
  introTitle?: string
  intro: string
  introImage?: string
  bodyHtml?: string
  ceoLetter?: AboutCeoLetter | null
  teamTitle?: string
  teamMembers?: AboutTeamMember[]
  resourcesTitle?: string
  resources?: AboutResourceItem[]
  customerStories?: AboutStoryItem[]
  mission: string
  vision?: string
  values?: AboutValueItem[]
  milestonesImage?: string
  milestones: Array<{ year: string; title: string; description: string; sortOrder?: number }>
  qualifications: AboutQualificationItem[]
  certificates?: AboutCertificateItem[]
  tabLabels?: string[]
  welfareTitle?: string
  welfareSubtitle?: string
  recruitSloganTitle?: string
  recruitSloganSubtitle?: string
  hrEmail?: string
  welfareItems?: AboutWelfareItem[]
  jobOpenings?: AboutJobItem[]
  joinTitle?: string
  joinButtonText?: string
  joinUrl?: string
  joinImage?: string
  offices?: AboutOfficeItem[]
}

export interface PrivacyPage {
  title?: string
  updatedAt: string
  bodyHtml: string
}

export interface ContactPage {
  title: string
  companyName?: string
  description: string
  formTitle?: string
  successText: string
  formEnabled: boolean
  smsVerifyEnabled?: boolean
  phone?: string
  email?: string
  address?: string
  hours?: string
  serviceHours?: string
  mapUrl?: string
  qrMediaId?: string | number | null
  qrImageUrl?: string | null
  qrLabel?: string
}

export interface LeadSubmitPayload {
  name: string
  phone: string
  smsCode?: string
  companyName: string
  demand: string
  sourcePath: string
  sourcePosition: string
  contentType?: string
  contentId?: number
  consent: boolean
  consentVersion: number
  hp?: string
}

export interface LeadSubmitResult {
  accepted: boolean
  receiptNo: string
}

export type AiDefaultMode = 'FULLSCREEN_AI' | 'HYBRID'
export type MascotMode = 'idle' | 'listening' | 'thinking' | 'speaking' | 'happy' | 'curious'

export interface PublicAiConfig {
  enabled: boolean
  defaultMode: AiDefaultMode
  theme: 'light' | 'dark'
  agentName: string
  welcomeTitle: string
  welcomeSubtitle: string
  voiceEnabled: boolean
  contextMemoryLimit?: number
  quickPrompts: string[]
}

export interface AiHistoryTurn {
  role: 'user' | 'assistant'
  content: string
}

export interface AiChatStreamPayload {
  sessionId: string
  message: string
  history: AiHistoryTurn[]
}

export interface AiRecommendedCard {
  id: string
  contentType: string
  title: string
  summary: string
  coverUrl: string
  url: string
  reason: string
}

export interface AiCitationItem {
  docId: string
  title: string
}

export interface AiLeadPrompt {
  enabled: boolean
  title: string
  prefillDemand: string
}

export interface AiDoneEvent {
  logId: string
  hitStatus: 'HIT' | 'LOW_CONFIDENCE' | 'OUT_OF_SCOPE' | 'ERROR' | string
  citations: AiCitationItem[]
}
