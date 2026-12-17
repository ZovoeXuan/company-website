import { createRouter, createWebHistory } from 'vue-router'
import { useAuth } from '@/stores/auth'

const AdminLayout = () => import('@/layouts/AdminLayout.vue')
const LoginView = () => import('@/views/LoginView.vue')
const DashboardView = () => import('@/views/DashboardView.vue')
const UsersView = () => import('@/views/UsersView.vue')
const AuditLogsView = () => import('@/views/AuditLogsView.vue')
const PasswordView = () => import('@/views/PasswordView.vue')
const ContentListView = () => import('@/views/ContentListView.vue')
const ContentEditorView = () => import('@/views/ContentEditorView.vue')
const CategoryView = () => import('@/views/CategoryView.vue')
const MediaView = () => import('@/views/MediaView.vue')
const SiteSettingsView = () => import('@/views/SiteSettingsView.vue')
const NavigationView = () => import('@/views/NavigationView.vue')
const AboutPageView = () => import('@/views/AboutPageView.vue')
const ContactPageView = () => import('@/views/ContactPageView.vue')
const PrivacyPageView = () => import('@/views/PrivacyPageView.vue')
const ServicePagesView = () => import('@/views/ServicePagesView.vue')
const HomeManageView = () => import('@/views/HomeManageView.vue')
const LeadListView = () => import('@/views/LeadListView.vue')
const PreviewHomeView = () => import('@/views/PreviewHomeView.vue')
const KbDocumentView = () => import('@/views/ai/KbDocumentView.vue')
const AiPlaygroundView = () => import('@/views/ai/AiPlaygroundView.vue')
const AiLogsView = () => import('@/views/ai/AiLogsView.vue')
const AiSettingsView = () => import('@/views/ai/AiSettingsView.vue')

const contentRoutes = (slug: string, contentType: string, title: string) => [
  {
    path: `contents/${slug}`,
    component: ContentListView,
    meta: { title: `${title}管理`, contentType, slug },
  },
  {
    path: `contents/${slug}/new`,
    component: ContentEditorView,
    meta: { title, contentType, slug },
  },
  {
    path: `contents/${slug}/create`,
    component: ContentEditorView,
    meta: { title, contentType, slug },
  },
  {
    path: `contents/${slug}/:id/edit`,
    component: ContentEditorView,
    meta: { title, contentType, slug },
  },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/login', name: 'login', component: LoginView, meta: { public: true } },
    {
      path: '/preview/home',
      name: 'preview-home',
      component: PreviewHomeView,
      meta: { title: '草稿预演工作台' },
    },
    {
      path: '/preview/:slug/:id',
      name: 'preview-content',
      component: PreviewHomeView,
      meta: { title: '内容草稿预览' },
    },
    {
      path: '/',
      component: AdminLayout,
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'dashboard', component: DashboardView, meta: { title: '工作台' } },
        { path: 'drafts', component: () => import('@/views/DraftsVersionsView.vue'), meta: { title: '草稿与版本' } },
        { path: 'settings/navigation', component: NavigationView, meta: { title: '导航与页脚链接' } },
        { path: 'settings/site', component: SiteSettingsView, meta: { title: '全站设置' } },
        { path: 'home', component: HomeManageView, meta: { title: '首页管理' } },
        ...contentRoutes('cases', 'CASE', '客户案例'),
        ...contentRoutes('news', 'NEWS', '新闻'),
        ...contentRoutes('products', 'PRODUCT', '产品'),
        { path: 'contents/solutions', redirect: '/pages/services' },
        { path: 'contents/solutions/:pathMatch(.*)*', redirect: '/pages/services' },
        ...contentRoutes('customers', 'CUSTOMER', '客户标识'),
        { path: 'contents/categories', component: CategoryView, meta: { title: '内容分类' } },
        { path: 'pages/services', component: ServicePagesView, meta: { title: '数字供应链专题' } },
        { path: 'pages/about', component: AboutPageView, meta: { title: '关于我们' } },
        { path: 'pages/contact', component: ContactPageView, meta: { title: '联系我们' } },
        { path: 'pages/privacy', component: PrivacyPageView, meta: { title: '隐私说明' } },
        { path: 'media', component: MediaView, meta: { title: '素材管理' } },
        { path: 'leads', component: LeadListView, meta: { title: '咨询管理', role: 'ADMIN' } },
        { path: 'ai/knowledge', component: KbDocumentView, meta: { title: '知识库文档' } },
        { path: 'ai/playground', component: AiPlaygroundView, meta: { title: '调教测试台' } },
        { path: 'ai/logs', component: AiLogsView, meta: { title: '访客需求池', role: 'ADMIN' } },
        { path: 'ai/settings', component: AiSettingsView, meta: { title: '智能体配置' } },
        { path: 'system/users', component: UsersView, meta: { title: '账号管理', role: 'ADMIN' } },
        { path: 'system/audit-logs', component: AuditLogsView, meta: { title: '操作日志', role: 'ADMIN' } },
        { path: 'profile/password', component: PasswordView, meta: { title: '修改密码' } },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/dashboard' },
  ],
})

router.beforeEach(async (to) => {
  if (to.meta.public) {
    return true
  }
  const { current, loaded, fetchMe } = useAuth()
  if (!loaded.value) {
    await fetchMe()
  }
  if (!current.value) {
    return { path: '/login', query: to.fullPath === '/' ? undefined : { redirect: to.fullPath } }
  }
  if (to.meta.role === 'ADMIN' && current.value.role !== 'ADMIN') {
    return { path: '/dashboard' }
  }
  return true
})

export default router
