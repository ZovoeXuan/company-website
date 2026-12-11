<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getSite } from '@/api/public'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import {
  isPlaceholderContact,
  resolvePublicContactEmails,
  resolvePublicPhone,
} from '@/utils/siteDisplay'
import type { ContactEmailItem, NavItem, SiteConfig } from '@/data/types'

const site = ref<SiteConfig | null>(null)

const footerGroups = computed(() => {
  const groups = site.value?.footer?.groups
  if (!Array.isArray(groups)) return []
  return groups.filter((g) => g && g.title && Array.isArray(g.links) && g.links.length > 0)
})

const contactEmails = computed<ContactEmailItem[]>(() =>
  resolvePublicContactEmails(site.value?.contactEmails, site.value?.contact?.email),
)

const servicePhone = computed(() =>
  resolvePublicPhone(site.value?.contact?.phone, null),
)

const qrList = computed(() => {
  const qrs = site.value?.footer?.qrCodes
  if (Array.isArray(qrs) && qrs.length > 0) {
    return qrs.filter((item) => item && item.imageUrl)
  }
  if (site.value?.contact?.qrImageUrl) {
    return [
      {
        label: site.value.contact.qrLabel || '官方二维码',
        imageUrl: site.value.contact.qrImageUrl,
      },
    ]
  }
  return []
})

function isExternal(link: NavItem) {
  const targetUrl = link.url || link.path || ''
  return link.linkType === 'URL' || /^https?:\/\//i.test(targetUrl)
}

async function reloadFooterConfig() {
  const siteData = await getSite().catch(() => null)
  if (siteData) site.value = siteData
}

useRealtimeSync(['siteConfigVersion'], () => {
  void reloadFooterConfig()
})

onMounted(reloadFooterConfig)
</script>

<template>
  <footer class="site-footer" role="contentinfo">
    <div class="g7-footer__container">
      <div class="g7-footer__main">
        <!-- 最左侧：品牌标识 -->
        <RouterLink to="/" class="foot_logo" aria-label="返回首页">
          <img
            v-if="site?.logoUrl"
            :src="site.logoUrl"
            :alt="site.logoAlt || site.siteName || '企业官网'"
            class="foot_logo__img"
          />
          <span v-else class="foot_logo__text">{{ site?.siteName || '鑫链科技' }}</span>
        </RouterLink>

        <!-- 中部：可调顺序的页脚导航分组 -->
        <nav v-if="footerGroups.length > 0" class="footMenu" aria-label="页脚导航">
          <dl v-for="group in footerGroups" :key="group.title" class="footMenu__col">
            <dt>{{ group.title }}</dt>
            <dd v-for="link in group.links" :key="link.label + link.path">
              <a
                v-if="isExternal(link)"
                :href="link.url || link.path"
                :target="link.newWindow ? '_blank' : undefined"
                :rel="link.newWindow ? 'noopener noreferrer' : undefined"
                class="foot_a2"
              >
                {{ link.label }}
              </a>
              <RouterLink v-else :to="link.path" class="foot_a2">
                {{ link.label }}
              </RouterLink>
            </dd>
          </dl>
        </nav>

        <!-- 右侧固定区：联系我们 / 关注我们 / 网站语言与版权 -->
        <div class="g7-footer__right">
          <dl class="footLx">
            <dt>联系我们</dt>
            <template v-for="(item, idx) in contactEmails" :key="idx">
              <dd class="footLx__row">
                <a :href="`mailto:${item.email}`" class="footLx__mail">{{ item.email }}</a>
                <p v-if="item.desc" class="footLx__desc">{{ item.desc }}</p>
              </dd>
            </template>
            <dd v-if="servicePhone" class="footLx__row">
              <a :href="`tel:${servicePhone.replace(/[\s-]/g, '')}`" class="footLx__mail">
                {{ servicePhone }}
              </a>
              <p class="footLx__desc">咨询热线</p>
            </dd>
            <dd
              v-if="site?.contact?.address && !isPlaceholderContact(site.contact.address)"
              class="footLx__addr"
            >
              地址：{{ site.contact.address }}
            </dd>
          </dl>

          <dl v-if="qrList.length > 0" class="footGz">
            <dt>关注我们</dt>
            <dd class="footGzItms">
              <div v-for="qr in qrList" :key="qr.label" class="footGz__item">
                <div class="footGz__box">
                  <img :src="qr.imageUrl || ''" :alt="qr.label" class="footGz__img" />
                </div>
                <span class="footGz__label">{{ qr.label }}</span>
              </div>
            </dd>
          </dl>

          <dl class="footLan">
            <dt>网站语言</dt>
            <dd class="footLan__lang">中文</dd>
            <dd class="footLan__legal">
              <RouterLink to="/privacy" class="foot_a2">隐私保护说明</RouterLink>
              <a
                v-if="site?.footer?.icp"
                :href="site.footer.icpUrl || 'https://beian.miit.gov.cn'"
                target="_blank"
                rel="noopener noreferrer"
                class="foot_a2"
              >
                {{ site.footer.icp }}
              </a>
              <a
                v-if="site?.footer?.policeText"
                :href="site.footer.policeUrl || 'https://www.beian.gov.cn'"
                target="_blank"
                rel="noopener noreferrer"
                class="foot_a2"
              >
                {{ site.footer.policeText }}
              </a>
              <p class="footLan__copy">
                {{
                  site?.footer?.copyright ||
                  `© ${new Date().getFullYear()} ${site?.siteName || ''} 保留所有权利`
                }}
              </p>
            </dd>
          </dl>
        </div>
      </div>
    </div>
  </footer>
</template>

<style scoped>
.site-footer {
  background: #0a0a0a;
  color: #ffffff;
  padding: clamp(48px, 4.48vw, 86px) 0 clamp(44px, 5.2vw, 92px);
  letter-spacing: 1px;
  border-top: none;
}

.g7-footer__container {
  width: 100%;
  max-width: 1530px;
  margin-inline: auto;
  padding-inline: 15px;
  box-sizing: border-box;
}

.g7-footer__main {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: clamp(20px, 2.2vw, 40px);
}

.foot_logo {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  max-width: 160px;
  text-decoration: none;
}

.foot_logo__img {
  height: 34px;
  width: auto;
  max-width: 150px;
  object-fit: contain;
  display: block;
  border-radius: 0;
}

.foot_logo__text {
  font-size: 18px;
  font-weight: 700;
  color: #ffffff;
  white-space: nowrap;
}

.footMenu {
  display: flex;
  flex: 1;
  min-width: 0;
  justify-content: space-evenly;
  gap: 20px;
}

.footMenu__col,
.footLx,
.footGz,
.footLan {
  margin: 0;
}

.footMenu__col dt,
.footLx dt,
.footGz dt,
.footLan dt {
  font-size: 16px;
  line-height: 30px;
  font-weight: 400;
  color: #828182;
  margin: 0 0 clamp(14px, 1.56vw, 24px);
  white-space: nowrap;
}

.footMenu__col dd,
.footLx dd,
.footGz dd,
.footLan dd {
  margin: 0;
}

.foot_a2 {
  display: inline-block;
  font-size: 14px;
  line-height: 30px;
  color: #ffffff;
  margin-bottom: 18px;
  text-decoration: none;
  transition: color 0.3s ease;
}

.foot_a2:hover {
  color: rgba(255, 255, 255, 0.8);
}

.footMenu__col dd:last-child .foot_a2 {
  margin-bottom: 0;
}

.g7-footer__right {
  display: flex;
  align-items: flex-start;
  gap: clamp(24px, 2.6vw, 48px);
  flex-shrink: 0;
}

.footLx__row {
  margin-bottom: 0;
}

.footLx__mail {
  display: inline-block;
  font-size: 16px;
  line-height: 30px;
  color: #ffffff;
  text-decoration: none;
  transition: color 0.3s ease;
}

.footLx__mail:hover {
  color: rgba(255, 255, 255, 0.8);
}

.footLx__desc {
  font-size: 14px;
  line-height: 28px;
  color: #828182;
  margin: 0 0 22px;
}

.footLx__addr {
  font-size: 13px;
  line-height: 22px;
  color: #828182;
  max-width: 240px;
}

.footGzItms {
  display: flex;
  gap: 14px;
}

.footGz__item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  transition: opacity 0.5s ease-in-out;
}

.footGzItms:hover .footGz__item {
  opacity: 0.65;
}

.footGzItms .footGz__item:hover {
  opacity: 1;
}

.footGz__box {
  width: 84px;
  height: 84px;
  background: #ffffff;
  padding: 4px;
  border-radius: 0;
  box-sizing: border-box;
}

.footGz__img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
  border-radius: 0;
}

.footGz__label {
  font-size: 12px;
  color: #828182;
  line-height: 1.4;
  text-align: center;
}

.footLan__lang {
  font-size: 14px;
  line-height: 30px;
  color: #ffffff;
  margin-bottom: 18px !important;
}

.footLan__legal {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
}

.footLan__legal .foot_a2 {
  margin-bottom: 8px;
}

.footLan__copy {
  font-size: 12px;
  line-height: 22px;
  color: #828182;
  margin: 4px 0 0;
  max-width: 220px;
}

@media (max-width: 1799px) {
  .g7-footer__container {
    max-width: 1170px;
  }

  .foot_a2 {
    line-height: 28px;
    margin-bottom: 12px;
  }

  .footLx__desc {
    margin-bottom: 14px;
  }
}

@media (max-width: 1199px) {
  .g7-footer__container {
    max-width: 970px;
  }

  .g7-footer__main {
    flex-wrap: wrap;
    gap: 32px 24px;
  }

  .foot_logo {
    max-width: 100%;
  }

  .footMenu {
    flex: 1 1 640px;
    justify-content: space-between;
  }

  .g7-footer__right {
    width: 100%;
    justify-content: space-between;
    padding-top: 28px;
    border-top: 1px solid rgba(255, 255, 255, 0.12);
  }
}

@media (max-width: 993px) {
  .g7-footer__container {
    max-width: 750px;
  }

  .footMenu {
    flex: 1 1 100%;
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 24px;
  }

  .g7-footer__right {
    flex-wrap: wrap;
    gap: 28px 36px;
  }
}

@media (max-width: 767px) {
  .site-footer {
    padding: 40px 0 44px;
  }

  .footMenu {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 24px 16px;
  }

  .g7-footer__right {
    flex-direction: column;
    gap: 24px;
  }

  .footLan__copy {
    max-width: 100%;
  }
}
</style>
