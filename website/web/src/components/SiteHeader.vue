<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { getSite } from '@/api/public'
import { openConsult } from '@/composables/consult'
import { openVideo } from '@/composables/videoModal'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import { HOME_FEATURE_ITEMS } from '@/data/homeFeatures'
import { resolvePublicPhone } from '@/utils/siteDisplay'
import type { MegaColumn, MegaSubItem, NavItem, SiteConfig } from '@/data/types'

interface HeaderMegaColumn extends MegaColumn {
  key?: string
  url?: string
}

const props = defineProps<{
  siteName?: string
  nav?: NavItem[]
  logoUrl?: string | null
  logoAlt?: string
  megaColumns?: MegaColumn[]
  megaCta?: { text: string; linkText: string } | null
}>()

const route = useRoute()
const site = ref<SiteConfig | null>(null)
const mobileOpen = ref(false)
const mobileServicesOpen = ref(false)
const scrolled = ref(false)
const megaOpen = ref(false)
let megaTimer: ReturnType<typeof setTimeout> | null = null

const isHomeTop = computed(() => route.path === '/' && !scrolled.value && !megaOpen.value)

const resolvedLogoUrl = computed(() => {
  if (props.logoUrl === '' || site.value?.logoUrl === '') return ''
  return props.logoUrl || site.value?.logoUrl || '/images/brand-logo.png'
})

const defaultNavItems: NavItem[] = [
  { label: '首页', path: '/' },
  { label: '数字供应链服务', path: '/products' },
  { label: '客户案例', path: '/cases' },
  { label: '新闻中心', path: '/news' },
  { label: '关于我们', path: '/about' },
  { label: '联系我们', path: '/contact' },
]

const LEGACY_PRODUCT_LABELS = new Set(['产品', '产品中心'])
const LEGACY_NEWS_LABELS = new Set(['新闻', '新闻动态', '新闻资讯'])

const navItems = computed<NavItem[]>(() => {
  const source =
    props.nav && props.nav.length > 0
      ? props.nav
      : site.value?.nav && site.value.nav.length > 0
        ? site.value.nav
        : defaultNavItems
  return source.map((item) => {
    const p = (item.path || item.url || '').trim()
    const rawLabel = item.label.trim()
    if (
      item.linkType === 'MEGA' ||
      LEGACY_PRODUCT_LABELS.has(rawLabel) ||
      (p === '/products' && rawLabel.includes('产品'))
    ) {
      return {
        ...item,
        label: LEGACY_PRODUCT_LABELS.has(rawLabel) ? '数字供应链服务' : item.label,
      }
    }
    if (p === '/news' || LEGACY_NEWS_LABELS.has(rawLabel)) {
      return {
        ...item,
        label: LEGACY_NEWS_LABELS.has(rawLabel) || rawLabel === '新闻中心' ? '新闻中心' : item.label,
        children: undefined,
      }
    }
    return item
  })
})

const featureMegaColumns = computed<HeaderMegaColumn[]>(() =>
  HOME_FEATURE_ITEMS.map((item) => ({
    key: item.key,
    title: item.title,
    url: item.url,
    items: item.subItems,
  })),
)

const megaColumns = computed<HeaderMegaColumn[]>(() => {
  const configured =
    props.megaColumns && props.megaColumns.length > 0
      ? props.megaColumns
      : site.value?.megaColumns && site.value.megaColumns.length > 0
        ? site.value.megaColumns
        : null
  if (!configured) {
    return featureMegaColumns.value
  }
  return configured.map((col, idx) => {
    const matched =
      HOME_FEATURE_ITEMS.find((f) => f.title === col.title.trim()) ??
      HOME_FEATURE_ITEMS[idx]
    return {
      key: `mega-col-${idx}`,
      title: col.title,
      url: col.url?.trim() || matched?.url || '/services/supply-chain',
      items: col.items ?? [],
    }
  })
})

const hasMegaMenu = computed(() => megaColumns.value.length > 0)

function getItemPath(item: NavItem): string {
  const p = (item.path || item.url || '').trim()
  if (p && p !== '#') return p
  if (item.label.includes('数字供应链') || item.label.includes('产品')) return '/products'
  if (item.label.includes('方案')) return '/services/supply-chain'
  if (item.label.includes('案例')) return '/cases'
  if (item.label.includes('新闻')) return '/news'
  if (item.label.includes('关于')) return '/about'
  if (item.label.includes('首页')) return '/'
  if (item.children && item.children.length > 0) {
    const validChild = item.children.find((c) => c.path || c.url)
    if (validChild) return (validChild.path || validChild.url || '').trim()
  }
  return ''
}

function isMegaTrigger(item: NavItem) {
  const p = getItemPath(item)
  if (p === '/news' || item.label.includes('新闻')) return false
  return (
    hasMegaMenu.value &&
    (item.linkType === 'MEGA' ||
      p === '/products' ||
      p.startsWith('/services/') ||
      item.label.includes('数字供应链') ||
      item.label.includes('产品') ||
      Boolean(item.children?.length))
  )
}

function openMega() {
  if (!hasMegaMenu.value) return
  if (megaTimer) clearTimeout(megaTimer)
  megaOpen.value = true
}

function closeMegaDelayed() {
  if (megaTimer) clearTimeout(megaTimer)
  megaTimer = setTimeout(() => {
    megaOpen.value = false
  }, 150)
}

function handleSubItemClick(sub: MegaSubItem) {
  megaOpen.value = false
  if (sub.isVideo && sub.videoUrl) {
    openVideo({ title: sub.videoTitle || sub.label, url: sub.videoUrl })
  }
}

function handleMegaLinkClick(targetPath?: string) {
  megaOpen.value = false
  if (targetPath && targetPath === route.fullPath && targetPath.includes('section=')) {
    window.dispatchEvent(new CustomEvent('sc-scroll-section'))
  }
}

function handleMobileServiceLinkClick(targetPath?: string) {
  mobileOpen.value = false
  mobileServicesOpen.value = false
  if (targetPath && targetPath === route.fullPath && targetPath.includes('section=')) {
    window.dispatchEvent(new CustomEvent('sc-scroll-section'))
  }
}

function isExternal(item: NavItem) {
  const targetUrl = item.url || item.path || ''
  return item.linkType === 'URL' || /^https?:\/\//i.test(targetUrl)
}

function isItemActive(item: NavItem): boolean {
  const currentPath = route.path
  const targetPath = getItemPath(item)

  // 首页：只有当当前路由严格为 '/' 时才激活
  if (targetPath === '/' || item.label === '首页') {
    return currentPath === '/'
  }

  // 处于首页时，其他任何菜单绝对不激活
  if (currentPath === '/') {
    return false
  }

  // 数字供应链服务顶栏项：匹配所有 /services/* 展示页与 /products* 页面
  if (
    targetPath === '/products' ||
    targetPath.startsWith('/services/') ||
    item.label.includes('数字供应链') ||
    item.label.includes('产品')
  ) {
    if (
      currentPath === '/services' ||
      currentPath.startsWith('/services/') ||
      currentPath === '/products' ||
      currentPath.startsWith('/products/')
    ) {
      return true
    }
  }

  // 无有效路径不激活
  if (!targetPath) {
    return false
  }

  // 精确匹配当前路由或以 targetPath/ 开头（如 /products 匹配 /products/3）
  if (currentPath === targetPath || currentPath.startsWith(`${targetPath}/`)) {
    return true
  }

  // 检查直接子级 children 是否包含当前路由
  if (item.children && item.children.length > 0) {
    const hasMatchingChild = item.children.some((child) => {
      const cp = (child.path || child.url || '').trim()
      if (!cp || cp === '/') return false
      return currentPath === cp || currentPath.startsWith(`${cp}/`)
    })
    if (hasMatchingChild) return true
  }

  return false
}

function handleCta() {
  mobileOpen.value = false
  mobileServicesOpen.value = false
  megaOpen.value = false
  openConsult({
    sourcePosition: 'NAVIGATION',
    title: '预约方案咨询',
  })
}

const displayPhone = computed(() =>
  resolvePublicPhone(site.value?.contact?.phone, null),
)

function onScroll() {
  scrolled.value = window.scrollY > 24
}

watch(
  () => route.fullPath,
  () => {
    mobileOpen.value = false
    mobileServicesOpen.value = false
    megaOpen.value = false
  },
)

async function reloadHeaderConfig() {
  const siteData = await getSite().catch(() => null)
  if (siteData) site.value = siteData
}

useRealtimeSync(['siteConfigVersion'], () => {
  void reloadHeaderConfig()
})

onMounted(async () => {
  onScroll()
  window.addEventListener('scroll', onScroll, { passive: true })
  await reloadHeaderConfig()
})

onBeforeUnmount(() => {
  window.removeEventListener('scroll', onScroll)
  if (megaTimer) clearTimeout(megaTimer)
})
</script>

<template>
  <header
    class="site-header"
    :class="{
      'is-home-top': isHomeTop,
      'is-scrolled': scrolled || megaOpen || !isHomeTop,
    }"
  >
    <div class="site-header__bar">
      <!-- 左侧：品牌标识 + 主导航 -->
      <div class="site-header__left">
        <RouterLink to="/" class="brand" aria-label="返回首页">
          <img
            v-if="resolvedLogoUrl"
            :src="resolvedLogoUrl"
            :alt="props.logoAlt || site?.logoAlt || props.siteName || site?.siteName || '鑫链科技'"
            class="brand__img"
          />
          <span v-else class="brand__text-fallback">{{ props.siteName || site?.siteName || '鑫链科技' }}</span>
        </RouterLink>

        <nav class="primary-nav" aria-label="主导航">
          <ul class="primary-nav__list">
            <li
              v-for="item in navItems"
              :key="item.label + (item.path || '')"
              class="primary-nav__item"
              @mouseenter="isMegaTrigger(item) ? openMega() : (megaOpen = false)"
              @mouseleave="isMegaTrigger(item) ? closeMegaDelayed() : undefined"
            >
              <a
                v-if="isExternal(item)"
                :href="item.url || item.path"
                :target="item.newWindow ? '_blank' : undefined"
                :rel="item.newWindow ? 'noopener noreferrer' : undefined"
                class="primary-nav__link"
              >
                <span>{{ item.label }}</span>
              </a>
              <span
                v-else-if="isMegaTrigger(item)"
                role="button"
                tabindex="0"
                class="primary-nav__link primary-nav__link--trigger"
                :class="{
                  'is-active': isItemActive(item),
                  'is-mega-open': megaOpen,
                }"
                @click.prevent="openMega"
                @keydown.enter.prevent="openMega"
              >
                {{ item.label }}
              </span>
              <RouterLink
                v-else
                :to="getItemPath(item)"
                class="primary-nav__link"
                :class="{
                  'is-active': isItemActive(item),
                }"
              >
                <span>{{ item.label }}</span>
              </RouterLink>
            </li>
          </ul>
        </nav>
      </div>

      <!-- 右侧：真实配置热线 + 咨询按钮（无伪双语切换） -->
      <div class="site-header__right">
        <a
          v-if="displayPhone"
          :href="`tel:${displayPhone.replace(/[\s-]/g, '')}`"
          class="header-hotline"
        >
          <span class="header-hotline__label">咨询热线：</span>
          <span class="header-hotline__num">{{ displayPhone }}</span>
        </a>

        <button type="button" class="header-cta" @click="handleCta">
          立即咨询
        </button>

        <button
          type="button"
          class="burger"
          :aria-expanded="mobileOpen"
          aria-controls="mobile-drawer"
          aria-label="展开或收起菜单"
          @click="mobileOpen = !mobileOpen"
        >
          <span></span>
          <span></span>
          <span></span>
        </button>
      </div>
    </div>

    <!-- 多列下拉面板：与数字供应链服务 4 套专题展示页直连 -->
    <Transition name="mega-fade">
      <div
        v-if="megaOpen && hasMegaMenu"
        class="mega-panel"
        @mouseenter="openMega"
        @mouseleave="closeMegaDelayed"
      >
        <div class="mega-panel__inner">
          <div v-for="col in megaColumns" :key="col.key || col.title" class="mega-col">
            <RouterLink
              :to="col.url || '/services/supply-chain'"
              class="mega-col__title"
              @click="megaOpen = false"
            >
              {{ col.title }}
            </RouterLink>
            <div class="mega-col__divider"></div>
            <ul class="mega-col__list">
              <li v-for="sub in col.items" :key="sub.label" class="mega-col__item">
                <a
                  v-if="sub.isVideo && sub.videoUrl"
                  href="javascript:void(0)"
                  class="mega-link"
                  @click.prevent="handleSubItemClick(sub)"
                >
                  <span class="mega-link__name">{{ sub.label }}</span>
                  <span v-if="sub.tag" class="mega-link__badge">{{ sub.tag }}</span>
                </a>
                <RouterLink
                  v-else
                  :to="sub.path || '/services/supply-chain'"
                  class="mega-link"
                  @click="handleMegaLinkClick(sub.path || '/services/supply-chain')"
                >
                  <span class="mega-link__name">{{ sub.label }}</span>
                  <span v-if="sub.tag" class="mega-link__badge">{{ sub.tag }}</span>
                </RouterLink>
              </li>
            </ul>
          </div>
        </div>
      </div>
    </Transition>

    <!-- 移动端抽屉 -->
    <div v-if="mobileOpen" id="mobile-drawer" class="mobile-drawer">
      <ul class="mobile-drawer__list">
        <li v-for="item in navItems" :key="item.label + (item.path || '')">
          <a
            v-if="isExternal(item)"
            :href="item.url || item.path"
            :target="item.newWindow ? '_blank' : undefined"
            :rel="item.newWindow ? 'noopener noreferrer' : undefined"
            class="mobile-drawer__link"
            @click="mobileOpen = false"
          >
            {{ item.label }}
          </a>
          <div v-else-if="isMegaTrigger(item)" class="mobile-drawer__accordion">
            <button
              type="button"
              class="mobile-drawer__link mobile-drawer__accordion-btn"
              :class="{ 'is-active': isItemActive(item) }"
              :aria-expanded="mobileServicesOpen"
              @click="mobileServicesOpen = !mobileServicesOpen"
            >
              <span>{{ item.label }}</span>
              <span
                class="mobile-drawer__chevron"
                :class="{ 'is-open': mobileServicesOpen }"
                aria-hidden="true"
              ></span>
            </button>
            <div v-if="mobileServicesOpen" class="mobile-drawer__subpanel">
              <div
                v-for="col in megaColumns"
                :key="col.key || col.title"
                class="mobile-drawer__group"
              >
                <RouterLink
                  :to="col.url || '/services/supply-chain'"
                  class="mobile-drawer__col-title"
                  @click="handleMobileServiceLinkClick(col.url || '/services/supply-chain')"
                >
                  {{ col.title }}
                </RouterLink>
                <div class="mobile-drawer__sublinks">
                  <RouterLink
                    v-for="sub in col.items"
                    :key="sub.label"
                    :to="sub.path || '/services/supply-chain'"
                    class="mobile-drawer__sublink"
                    @click="handleMobileServiceLinkClick(sub.path || '/services/supply-chain')"
                  >
                    {{ sub.label }}
                  </RouterLink>
                </div>
              </div>
            </div>
          </div>
          <RouterLink
            v-else
            :to="getItemPath(item)"
            class="mobile-drawer__link"
            :class="{ 'is-active': isItemActive(item) }"
            @click="mobileOpen = false"
          >
            {{ item.label }}
          </RouterLink>
        </li>
      </ul>
      <div class="mobile-drawer__foot">
        <a
          v-if="displayPhone"
          :href="`tel:${displayPhone.replace(/[\s-]/g, '')}`"
          class="mobile-drawer__phone"
        >
          咨询热线：{{ displayPhone }}
        </a>
        <button type="button" class="header-cta header-cta--full" @click="handleCta">
          立即咨询
        </button>
      </div>
    </div>
  </header>
</template>

<style scoped>
.site-header {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  z-index: 60;
  height: 88px;
  transition: background-color 0.22s ease, box-shadow 0.22s ease;
  background: #ffffff;
  border-bottom: none;
  color: #333333;
  box-shadow: 0 3px 6px rgba(0, 0, 0, 0.16);
}

.site-header.is-home-top {
  background: #ffffff;
  border-bottom: none;
  color: #333333;
}

.site-header.is-scrolled {
  background: #ffffff;
  color: #333333;
  box-shadow: 0 3px 6px rgba(0, 0, 0, 0.16);
}

.site-header__bar {
  width: 100%;
  max-width: none;
  height: 88px;
  padding: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0;
  box-sizing: border-box;
}

.site-header__left {
  display: flex;
  align-items: center;
  gap: 0;
  height: 100%;
}

.brand {
  min-width: 330px;
  height: 100%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  text-decoration: none;
  flex-shrink: 0;
}

.brand__img {
  height: 50px;
  width: auto;
  display: block;
  object-fit: contain;
}

@media (max-width: 1320px) {
  .brand {
    min-width: 240px;
    padding-left: 20px;
    justify-content: flex-start;
  }
}

.primary-nav {
  height: 100%;
}

.primary-nav__list {
  display: flex;
  align-items: center;
  gap: 0;
  height: 100%;
  list-style: none;
  margin: 0;
  padding: 0;
}

.primary-nav__item {
  position: relative;
  height: 100%;
  display: flex;
  align-items: center;
}

.primary-nav__link {
  position: relative;
  height: 50px;
  line-height: 50px;
  padding: 0 20px;
  display: inline-flex;
  align-items: center;
  font-size: 16px;
  font-weight: 400;
  letter-spacing: normal;
  color: #333333;
  text-decoration: none;
  transition: color 0.2s ease;
  white-space: nowrap;
}

.primary-nav__link--trigger {
  cursor: pointer;
  user-select: none;
}

@media (max-width: 1320px) {
  .primary-nav__link {
    padding: 0 14px;
  }
}

.primary-nav__link:hover,
.primary-nav__link.is-mega-open {
  color: var(--c-brand);
}

.primary-nav__link.is-active {
  font-weight: 400;
  color: var(--c-brand);
}

.site-header.is-home-top .primary-nav__link.is-active {
  color: var(--c-brand);
}

.site-header__right {
  display: flex;
  align-items: center;
  gap: 20px;
  margin-right: 100px;
}

@media (max-width: 1320px) {
  .site-header__right {
    margin-right: 36px;
  }
}

.header-hotline {
  display: inline-flex;
  align-items: center;
  font-size: 14px;
  color: #475569;
  text-decoration: none;
  white-space: nowrap;
}

.header-hotline__label {
  opacity: 0.8;
}

.header-hotline__num {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: #0f172a;
}

.header-cta {
  width: 146px;
  height: 38px;
  line-height: 38px;
  padding: 0;
  border: none;
  border-radius: 19px;
  background: var(--c-brand, #2563eb);
  color: #ffffff;
  font-size: 16px;
  font-weight: 400;
  cursor: pointer;
  transition: background-color 0.2s ease, opacity 0.2s ease;
  white-space: nowrap;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.header-cta:hover {
  background: var(--c-brand-dark, #1d4ed8);
}

.header-cta--full {
  width: 100%;
  height: 42px;
  border-radius: 21px;
}

.brand__text-fallback {
  display: inline-flex;
  align-items: center;
  height: 44px;
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 0.04em;
  color: #1d2129;
  white-space: nowrap;
}

.mega-panel {
  position: absolute;
  top: 88px;
  left: 0;
  right: 0;
  background: #ffffff;
  border: none;
  box-shadow: 0 2px 12px 0 rgba(0, 0, 0, 0.1);
  padding: 12px 32px 24px;
  box-sizing: border-box;
}

.mega-panel__inner {
  width: 100%;
  max-width: 1244px;
  margin: 0 auto;
  padding: 0;
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  align-items: flex-start;
  gap: 24px 68px;
  box-sizing: border-box;
}

.mega-col {
  flex: 0 0 260px;
  width: 260px;
  text-align: left;
}

@media (max-width: 1320px) {
  .mega-panel {
    padding: 12px 20px 22px;
  }

  .mega-panel__inner {
    max-width: 1184px;
    gap: 22px 48px;
  }
}

.mega-col__title {
  display: block;
  font-size: 20px;
  font-weight: 400;
  line-height: 50px;
  color: #000000;
  text-align: center;
  text-decoration: none;
  margin: 0 0 10px 0;
  padding: 0;
  transition: color 0.2s ease;
  cursor: pointer;
}

.mega-col__title:hover {
  color: var(--c-brand);
}

.mega-col__divider {
  width: 100%;
  height: 1px;
  background-color: #bcbec2;
  border: none;
  margin-bottom: 16px;
}

.mega-col__list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 4px 24px;
}

.mega-link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0;
  margin: 0;
  background: transparent;
  text-decoration: none;
}

.mega-link:hover {
  background: transparent;
}

.mega-link__name {
  font-size: 16px;
  font-weight: 400;
  line-height: 2.3;
  color: #666666;
  white-space: nowrap;
  transition: color 0.2s ease;
}

.mega-link:hover .mega-link__name {
  color: var(--c-brand);
}

.mega-link__badge {
  font-size: 11px;
  font-weight: 600;
  color: var(--c-brand);
  background: var(--c-brand-soft);
  padding: 1px 6px;
  border-radius: 4px;
}

.mega-fade-enter-active,
.mega-fade-leave-active {
  transition: opacity 0.16s ease, transform 0.16s ease;
}

.mega-fade-enter-from,
.mega-fade-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

.burger {
  display: none;
  width: 38px;
  height: 38px;
  border: 1px solid currentColor;
  border-radius: 6px;
  background: transparent;
  color: inherit;
  padding: 9px 8px;
  cursor: pointer;
}

.burger span {
  display: block;
  height: 2px;
  background: currentColor;
  margin: 4px 0;
}

.mobile-drawer {
  background: #ffffff;
  color: #0f172a;
  border-bottom: 1px solid #e2e8f0;
  padding: 16px 24px 24px;
  max-height: calc(100dvh - 88px);
  overflow-y: auto;
}

.mobile-drawer__list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.mobile-drawer__link {
  display: block;
  padding: 12px 0;
  border-bottom: 1px solid #f1f5f9;
  font-size: 15px;
  font-weight: 500;
  color: #0f172a;
}

.mobile-drawer__accordion-btn {
  width: 100%;
  background: transparent;
  border-top: none;
  border-left: none;
  border-right: none;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.mobile-drawer__chevron {
  width: 8px;
  height: 8px;
  border-right: 1.8px solid currentColor;
  border-bottom: 1.8px solid currentColor;
  transform: rotate(45deg);
  transition: transform 0.2s ease;
  margin-right: 4px;
}

.mobile-drawer__chevron.is-open {
  transform: rotate(-135deg);
}

.mobile-drawer__subpanel {
  padding: 10px 12px 14px;
  background: #f8fafc;
  border-bottom: 1px solid #f1f5f9;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.mobile-drawer__group {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.mobile-drawer__col-title {
  font-size: 14.5px;
  font-weight: 600;
  color: #0f172a;
  line-height: 1.5;
  transition: color 0.2s ease;
}

.mobile-drawer__col-title:hover {
  color: var(--c-brand, #2563eb);
}

.mobile-drawer__sublinks {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  padding-left: 10px;
  border-left: 2px solid #cbd5e1;
}

.mobile-drawer__sublink {
  font-size: 13.5px;
  color: #475569;
  line-height: 1.8;
  transition: color 0.2s ease;
}

.mobile-drawer__sublink:hover {
  color: var(--c-brand, #2563eb);
}

.mobile-drawer__link.is-active {
  color: #2563eb;
  font-weight: 600;
}

.mobile-drawer__foot {
  margin-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.mobile-drawer__phone {
  font-size: 14px;
  font-weight: 600;
  color: #0f172a;
}

@media (max-width: 1080px) {
  .primary-nav,
  .header-hotline {
    display: none;
  }
  .burger {
    display: inline-block;
  }
  .site-header__bar {
    padding: 0 20px;
  }
  .brand {
    min-width: auto;
    padding-left: 0;
  }
  .site-header__right {
    margin-right: 0;
  }
  .header-cta {
    width: 112px;
    height: 36px;
    line-height: 36px;
    font-size: 14px;
    border-radius: 18px;
  }
}

@media (max-width: 767px) {
  .brand__img {
    height: 36px;
  }
}
</style>
