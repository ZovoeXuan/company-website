import { createRouter, createWebHistory } from 'vue-router'
import { isDraftPreviewMode } from '@/composables/previewMode'
import SiteLayout from '@/layouts/SiteLayout.vue'
import HomeView from '@/views/HomeView.vue'
import SupplyChainShowcaseView from '@/views/SupplyChainShowcaseView.vue'
import ProductListView from '@/views/ProductListView.vue'
import CaseListView from '@/views/CaseListView.vue'
import CaseDetailView from '@/views/CaseDetailView.vue'
import NewsListView from '@/views/NewsListView.vue'
import NewsDetailView from '@/views/NewsDetailView.vue'
import AboutView from '@/views/AboutView.vue'
import ContactView from '@/views/ContactView.vue'
import PrivacyView from '@/views/PrivacyView.vue'
import NotFoundView from '@/views/NotFoundView.vue'

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) return savedPosition
    if (to.path === from.path && (to.query.section !== undefined || to.query.mode !== from.query.mode)) return false
    if (to.hash) return { el: to.hash, behavior: 'smooth' }
    return { top: 0 }
  },
  routes: [
    {
      path: '/',
      component: SiteLayout,
      children: [
        { path: '', name: 'home', component: HomeView },
        { path: 'services/:slug', name: 'service-showcase', component: SupplyChainShowcaseView },
        { path: 'products', name: 'products', component: ProductListView },
        { path: 'products/:id', redirect: (to) => ({ path: '/products', query: to.query }) },
        { path: 'solutions', redirect: (to) => ({ path: '/services/supply-chain', query: to.query }) },
        { path: 'solutions/:id', redirect: (to) => ({ path: '/services/supply-chain', query: to.query }) },
        { path: 'cases', name: 'cases', component: CaseListView },
        { path: 'cases/:id', name: 'case-detail', component: CaseDetailView },
        { path: 'news', name: 'news', component: NewsListView },
        { path: 'news/:id', name: 'news-detail', component: NewsDetailView },
        { path: 'about', name: 'about', component: AboutView },
        { path: 'contact', name: 'contact', component: ContactView },
        { path: 'privacy', name: 'privacy', component: PrivacyView },
        { path: ':pathMatch(.*)*', name: 'not-found', component: NotFoundView },
      ],
    },
  ],
})

router.beforeEach((to) => {
  if (to.query.preview === 'live') return true
  if (isDraftPreviewMode() && to.query.preview !== 'draft') {
    return {
      path: to.path,
      hash: to.hash,
      query: { ...to.query, preview: 'draft' },
      replace: true,
    }
  }
  return true
})

export default router
