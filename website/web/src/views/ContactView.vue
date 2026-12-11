<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import ConsultForm from '@/components/ConsultForm.vue'
import { getAbout, getContactPage, getSite } from '@/api/public'
import { isVideoMediaUrl } from '@/composables/livePreviewBridge'
import { usePageMeta } from '@/composables/usePageMeta'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import { isPlaceholderContact, resolvePublicContactEmails } from '@/utils/siteDisplay'
import type { AboutPage, ContactPage, SiteConfig } from '@/data/types'

const site = ref<SiteConfig | null>(null)
const page = ref<ContactPage | null>(null)
const about = ref<AboutPage | null>(null)
const activeCity = ref('')

usePageMeta(() => ({
  title: page.value?.title || '联系我们',
  description: page.value?.description || '全国服务网络、各地分部与在线咨询。',
}))

interface BranchOffice {
  id: string
  city: string
  name: string
  phone: string
  address: string
  photo: string
  mapX: number
  mapY: number
}

const branches = computed<BranchOffice[]>(() => {
  if (about.value?.showOffices === false) return []
  const offices = about.value?.offices
  if (!Array.isArray(offices)) return []
  return offices.map((off, idx) => ({
    id: `${off.city || 'office'}-${idx}`,
    city: off.city || '',
    name: off.city || '',
    phone: isPlaceholderContact(off.phone) ? '' : (off.phone || '').trim(),
    address: off.address || '',
    photo: off.image || '',
    mapX: typeof off.mapX === 'number' ? off.mapX : 66,
    mapY: typeof off.mapY === 'number' ? off.mapY : 48,
  }))
})

const currentBranch = computed(() => {
  return branches.value.find((b) => b.id === activeCity.value) || branches.value[0] || null
})

const branchItemRefs = ref<Array<HTMLElement | null>>([])

function setBranchItemRef(el: unknown, idx: number) {
  branchItemRefs.value[idx] = el instanceof HTMLElement ? el : null
}

function selectBranchFromMap(id: string, idx: number) {
  activeCity.value = id
  const target = branchItemRefs.value[idx]
  if (target) {
    target.scrollIntoView({ block: 'nearest', behavior: 'smooth' })
  }
}

const KNOWN_CITIES = [
  '珠海',
  '广州',
  '深圳',
  '香港',
  '北京',
  '上海',
  '成都',
  '西安',
  '杭州',
  '南京',
  '武汉',
  '重庆',
  '天津',
  '苏州',
  '厦门',
  '大湾区',
]

function shortCityLabel(city: string): string {
  const matched = KNOWN_CITIES.find((c) => city.includes(c))
  if (matched) return matched
  return city.replace(/(总部|研发中心|项目交付中心|交付中心|运营中心|服务中心|分公司|办事处).*/g, '').slice(0, 3) || city.slice(0, 2)
}

function isLeftLabel(city: string): boolean {
  return ['深圳', '珠海', '西安', '成都'].some((k) => city.includes(k))
}

function popupAlignClass(mapX: number): string {
  if (mapX > 72) return 'is-shift-left'
  if (mapX < 25) return 'is-shift-right'
  return ''
}

const servicePhone = computed(() => {
  const candidate = page.value?.phone || site.value?.contact?.phone
  return isPlaceholderContact(candidate) ? '' : candidate!.trim()
})

const businessEmail = computed(() => {
  const candidate = page.value?.email || site.value?.contact?.email
  return isPlaceholderContact(candidate) ? '' : candidate!.trim()
})

const extraEmails = computed(() =>
  resolvePublicContactEmails(site.value?.contactEmails, null),
)

async function loadContact() {
  const [siteConfig, contactPage, aboutPage] = await Promise.all([
    getSite().catch(() => null),
    getContactPage().catch(() => null),
    getAbout().catch(() => null),
  ])
  site.value = siteConfig
  page.value = contactPage
  about.value = aboutPage
  if (branches.value.length > 0 && !branches.value.some((b) => b.id === activeCity.value)) {
    activeCity.value = branches.value[0].id
  }
}

useRealtimeSync(['siteConfigVersion', 'aboutVersion'], () => {
  void loadContact()
})

onMounted(loadContact)
</script>

<template>
  <div>
    <PageHeader
      :title="page?.title || '联系我们'"
      :description="page?.description || '全国本地化技术支持与专属客户成功团队，随时响应您的业务诉求。'"
      eyebrow="CONTACT"
      tone="light"
      centered
      :crumbs="[{ label: '首页', path: '/' }, { label: '联系我们' }]"
    />

    <!-- 全国分支网点交互视窗（G7 风格）：单源读取 ABOUT.offices，未配置或关闭时不显示 -->
    <section v-if="branches.length > 0 && currentBranch" class="branch-section">
      <div class="branch-section__inner">
        <div class="branch-section__head">
          <p class="kicker">NATIONAL NETWORK</p>
          <h2 class="branch-section__title">全国服务分支网络</h2>
          <p class="branch-section__sub">本地化技术支持与专属客户服务团队</p>
        </div>

        <div class="g7-contact-wrap">
          <!-- 左侧：分支机构滚动列表 -->
          <div class="g7-office-list" role="tablist" aria-label="全国服务分支网络">
            <button
              v-for="(b, bIdx) in branches"
              :key="b.id"
              :ref="(el) => setBranchItemRef(el, bIdx)"
              type="button"
              role="tab"
              :aria-selected="currentBranch.id === b.id"
              class="g7-office-item"
              :class="{ 'is-active': currentBranch.id === b.id }"
              @mouseenter="activeCity = b.id"
              @click="activeCity = b.id"
            >
              <strong>{{ b.city }}</strong>
              <p v-if="b.phone">
                <span>电话：</span>
                <a :href="`tel:${b.phone.replace(/[\s-]/g, '')}`" @click.stop>{{ b.phone }}</a>
              </p>
              <p v-if="b.address"><span>地址：</span>{{ b.address }}</p>
            </button>
          </div>

          <!-- 右侧：G7 点阵世界地图 + 城市打点 + 悬停实景弹窗 -->
          <div class="g7-map-panel">
            <div class="g7-map-canvas">
              <img
                :src="'/images/g7-world-dots.png'"
                alt=""
                aria-hidden="true"
                class="g7-map-bg"
              />

              <button
                v-for="(b, bIdx) in branches"
                :key="`pin-${b.id}`"
                type="button"
                class="g7-map-pin"
                :class="{ 'is-active': currentBranch.id === b.id }"
                :style="{
                  left: `${b.mapX}%`,
                  top: `${b.mapY}%`,
                }"
                :aria-label="`${b.city} 位置`"
                @mouseenter="selectBranchFromMap(b.id, bIdx)"
                @click="selectBranchFromMap(b.id, bIdx)"
              >
                <i class="g7-map-pin__dot" aria-hidden="true"></i>
                <span
                  class="g7-map-pin__label"
                  :class="{ 'is-left': isLeftLabel(b.city) }"
                >
                  {{ shortCityLabel(b.city) }}
                </span>

                <div
                  class="g7-map-popup"
                  :class="popupAlignClass(b.mapX)"
                  aria-hidden="true"
                >
                  <video
                    v-if="b.photo && isVideoMediaUrl(b.photo)"
                    :src="b.photo"
                    class="g7-map-popup__media"
                    autoplay
                    muted
                    loop
                    playsinline
                  ></video>
                  <img
                    v-else-if="b.photo"
                    :src="b.photo"
                    :alt="b.name"
                    class="g7-map-popup__media"
                  />
                  <div v-else class="g7-map-popup__empty">{{ b.name }}</div>
                </div>
              </button>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 在线咨询表单与直连热线 -->
    <section class="section">
      <div class="container layout">
        <div class="info" v-reveal>
          <p class="kicker">DIRECT LINE</p>
          <h2 class="info__title">直接联系</h2>
          <dl class="info__list">
            <div v-if="page?.companyName || site?.contact?.companyName" class="info__row">
              <dt>公司名称</dt>
              <dd>{{ page?.companyName || site?.contact?.companyName }}</dd>
            </div>
            <div v-if="servicePhone" class="info__row">
              <dt>服务热线</dt>
              <dd>
                <a class="info__link info__link--phone" :href="`tel:${servicePhone.replace(/[\s-]/g, '')}`">
                  {{ servicePhone }}
                </a>
              </dd>
            </div>
            <div v-if="businessEmail" class="info__row">
              <dt>商务合作</dt>
              <dd><a class="info__link" :href="`mailto:${businessEmail}`">{{ businessEmail }}</a></dd>
            </div>
            <div v-if="page?.address || site?.contact?.address" class="info__row">
              <dt>总部地址</dt>
              <dd>
                <span>{{ page?.address || site?.contact?.address }}</span>
                <a
                  v-if="page?.mapUrl && /^https?:\/\//i.test(page.mapUrl)"
                  :href="page.mapUrl"
                  target="_blank"
                  rel="noopener noreferrer"
                  style="margin-left: 10px; font-size: 13px; color: var(--c-brand);"
                >查看地图 →</a>
              </dd>
            </div>
            <template v-if="extraEmails.length > 0">
              <div v-for="(item, idx) in extraEmails" :key="idx" class="info__row">
                <dt>{{ item.desc || '联系邮箱' }}</dt>
                <dd><a class="info__link" :href="`mailto:${item.email}`">{{ item.email }}</a></dd>
              </div>
            </template>
            <div v-else-if="!businessEmail" class="info__row">
              <dt>官方邮箱</dt>
              <dd>暂未公开</dd>
            </div>
            <div v-if="page?.hours || site?.contact.hours" class="info__row">
              <dt>服务时间</dt>
              <dd>{{ page?.hours || site?.contact.hours }}</dd>
            </div>
          </dl>
        </div>

        <div class="form-wrap" v-reveal="120">
          <div class="form-head">
            <p class="kicker">START A CONVERSATION</p>
            <h2 class="form__title">{{ page?.formTitle || '预约专业方案沟通' }}</h2>
            <p class="form__desc">留下联系方式与业务痛点，资深行业顾问将在 4 小时内与您接洽。</p>
          </div>
          <div v-if="!page || page.formEnabled === false" class="form-closed-notice">
            <p>在线咨询通道暂未开启，如有业务咨询请直接拨打上方服务热线或发送邮件。</p>
          </div>
          <ConsultForm v-else source-position="CONTACT" :success-text="page?.successText" />
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.branch-section {
  background: #eff2f7;
  padding: 80px 20px 88px;
}

.branch-section__inner {
  max-width: 1180px;
  margin: 0 auto;
}

.branch-section__head {
  text-align: center;
}

.branch-section__title {
  font-size: clamp(28px, 2.2vw, 36px);
  font-weight: 700;
  color: #111827;
  margin: 6px 0 10px;
  line-height: 1.3;
}

.branch-section__sub {
  margin: 0;
  font-size: 15px;
  color: #64748b;
}

.g7-contact-wrap {
  margin-top: 48px;
  display: flex;
  align-items: flex-start;
  gap: 36px;
  position: relative;
}

.g7-office-list {
  width: 510px;
  flex-shrink: 0;
  max-height: 490px;
  overflow-y: auto;
  padding-right: 18px;
  box-sizing: border-box;
}

.g7-office-list::-webkit-scrollbar {
  width: 4px;
}

.g7-office-list::-webkit-scrollbar-track {
  background: #d8e0eb;
  border-radius: 2px;
}

.g7-office-list::-webkit-scrollbar-thumb {
  background: #64748b;
  border-radius: 2px;
}

.g7-office-item {
  padding: 22px 32px;
  cursor: pointer;
  background: transparent;
  border-radius: 6px;
  transition: background-color 0.3s ease, box-shadow 0.3s ease;
  text-align: left;
  width: 100%;
  border: none;
  display: block;
  font-family: inherit;
  box-sizing: border-box;
}

.g7-office-item + .g7-office-item {
  margin-top: 6px;
}

.g7-office-item.is-active {
  background: #ffffff;
  box-shadow: 0 6px 20px rgba(15, 23, 42, 0.05);
}

.g7-office-item strong {
  font-size: 20px;
  font-weight: 700;
  color: #222222;
  line-height: 1.5;
  letter-spacing: 1px;
  display: block;
  margin-bottom: 8px;
}

.g7-office-item p {
  margin: 0;
  font-size: 15px;
  line-height: 1.85;
  color: #333333;
}

.g7-office-item p span {
  color: #969696;
}

.g7-office-item p a {
  color: inherit;
  text-decoration: none;
}

.g7-office-item p a:hover {
  color: var(--c-brand, #2563eb);
}

.g7-map-panel {
  flex: 1;
  min-width: 0;
  position: relative;
  min-height: 490px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.g7-map-canvas {
  position: relative;
  width: 100%;
  max-width: 680px;
  aspect-ratio: 854 / 609;
}

.g7-map-bg {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
  user-select: none;
  pointer-events: none;
}

.g7-map-pin {
  position: absolute;
  transform: translate(-50%, -50%);
  background: transparent;
  border: none;
  padding: 4px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  z-index: 5;
  font-family: inherit;
}

.g7-map-pin.is-active {
  z-index: 20;
}

.g7-map-pin__dot {
  display: block;
  width: 15px;
  height: 15px;
  border-radius: 50%;
  background: #ffffff;
  border: 4px solid #cbd5e1;
  box-sizing: border-box;
  transition: border-color 0.25s ease, transform 0.25s ease;
}

.g7-map-pin.is-active .g7-map-pin__dot {
  border-color: #111827;
  transform: scale(1.12);
}

.g7-map-pin__label {
  position: absolute;
  left: calc(100% + 2px);
  top: 50%;
  transform: translateY(-50%);
  font-size: 14px;
  font-weight: 500;
  color: #111827;
  white-space: nowrap;
  pointer-events: none;
}

.g7-map-pin__label.is-left {
  left: auto;
  right: calc(100% + 2px);
}

.g7-map-popup {
  position: absolute;
  bottom: calc(100% + 14px);
  left: 50%;
  width: 300px;
  height: 170px;
  border: 3px solid #111827;
  background: #111827;
  border-radius: 0;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.22);
  transform: translateX(-50%) scale(0.85);
  transform-origin: bottom center;
  opacity: 0;
  pointer-events: none;
  transition: transform 0.35s ease, opacity 0.35s ease;
  z-index: 25;
  box-sizing: border-box;
}

.g7-map-popup::after {
  content: '';
  position: absolute;
  top: 100%;
  left: 50%;
  transform: translateX(-50%);
  width: 0;
  height: 0;
  border-top: 10px solid #111827;
  border-left: 8px solid transparent;
  border-right: 8px solid transparent;
}

.g7-map-popup.is-shift-left {
  transform: translateX(-78%) scale(0.85);
  transform-origin: bottom 78%;
}

.g7-map-popup.is-shift-left::after {
  left: 78%;
}

.g7-map-popup.is-shift-right {
  transform: translateX(-22%) scale(0.85);
  transform-origin: bottom 22%;
}

.g7-map-popup.is-shift-right::after {
  left: 22%;
}

.g7-map-pin.is-active .g7-map-popup {
  opacity: 1;
  transform: translateX(-50%) scale(1);
  pointer-events: auto;
}

.g7-map-pin.is-active .g7-map-popup.is-shift-left {
  transform: translateX(-78%) scale(1);
}

.g7-map-pin.is-active .g7-map-popup.is-shift-right {
  transform: translateX(-22%) scale(1);
}

.g7-map-popup__media {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  border-radius: 0;
}

.g7-map-popup__empty {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #e2e8f0;
  font-size: 14px;
}

@media (max-width: 960px) {
  .g7-contact-wrap {
    flex-direction: column;
    align-items: stretch;
    gap: 28px;
  }

  .g7-office-list {
    width: 100%;
    max-height: 360px;
    padding-right: 10px;
  }

  .g7-map-panel {
    min-height: 360px;
  }
}

@media (max-width: 767px) {
  .branch-section {
    padding: 64px 16px 72px;
  }

  .g7-office-item {
    padding: 16px 20px;
  }

  .g7-office-item strong {
    font-size: 18px;
  }

  .g7-map-popup {
    width: 220px;
    height: 126px;
  }
}

/* 直连与表单 */
.layout {
  display: grid;
  grid-template-columns: 0.9fr 1.1fr;
  gap: 80px;
  align-items: start;
}

@media (max-width: 993px) {
  .layout {
    grid-template-columns: 1fr;
    gap: 48px;
  }
}

.info__title {
  font-size: clamp(26px, 3vw, 36px);
  letter-spacing: -0.03em;
  margin-bottom: 28px;
}

.info__list {
  margin: 0;
  border-top: 1px solid var(--c-border);
}

.info__row {
  display: grid;
  grid-template-columns: 90px minmax(0, 1fr);
  gap: 16px;
  padding: 18px 0;
  border-bottom: 1px solid var(--c-border);
  font-size: 15px;
}

.info__row dt {
  color: var(--c-text-subtle);
  font-size: 13px;
  padding-top: 2px;
}

.info__link {
  color: var(--c-text);
  font-weight: 500;
}

.info__link--phone {
  font-size: 20px;
  font-weight: 700;
  color: var(--c-brand, #5b4be8);
}

.info__link:hover {
  color: var(--c-brand);
}

.form-head {
  margin-bottom: 28px;
}

.form__title {
  font-size: 28px;
  margin: 4px 0 8px;
}

.form__desc {
  font-size: 14px;
  color: var(--c-text-subtle);
}

.form-closed-notice {
  padding: 32px 24px;
  background: var(--c-surface, #f8fafc);
  border: 1px dashed var(--c-border, #e2e8f0);
  border-radius: 8px;
  text-align: center;
  color: var(--c-text-subtle);
  font-size: 14px;
}
</style>
