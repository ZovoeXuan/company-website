<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuth } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const { current, logout } = useAuth()

const isCollapse = ref(false)
const isAdmin = computed(() => current.value?.role === 'ADMIN')

// 侧边栏高亮智能追踪
const activeMenu = computed(() => {
  const p = route.path
  if (p === '/drafts') return '/drafts'
  if (p === '/home') return '/home'
  if (p === '/pages/about') return '/pages/about'
  if (p === '/pages/services') return '/pages/services'
  if (p === '/settings/navigation') return '/settings/navigation'
  if (p === '/settings/site') return '/settings/site'
  if (p === '/contents/categories') return '/contents/categories'
  if (p.startsWith('/contents/products')) return '/contents/products'
  if (p.startsWith('/contents/cases')) return '/contents/cases'
  if (p.startsWith('/contents/news')) return '/contents/news'
  if (p.startsWith('/contents/customers')) return '/contents/customers'
  if (p.startsWith('/ai/')) return p
  return p
})

// ==================== 全局 ⌘K / Ctrl+K 命令面板 ====================
interface CmdAction {
  id: string
  title: string
  category: string
  path: string
  keywords: string
  adminOnly?: boolean
}

const ALL_COMMANDS: CmdAction[] = [
  { id: 'studio', title: '打开实景预演工作台', category: '核心推荐', path: '/preview/home', keywords: 'preview studio 预演 可视化 画布 首页 实景' },
  { id: 'dash', title: '工作台总览', category: '工作台', path: '/dashboard', keywords: 'dashboard 工作台 拓扑 地图 总览' },
  { id: 'drafts-versions', title: '草稿与版本中心', category: '工作台', path: '/drafts', keywords: 'drafts versions 草稿 版本 回滚 复原' },
  { id: 'site-basic', title: '全站设置', category: '站点管理', path: '/settings/site?tab=basic', keywords: 'site seo logo icp 品牌 备案' },
  { id: 'site-footer', title: '页脚分组、二维码与邮箱', category: '站点管理', path: '/settings/site?tab=footer', keywords: 'footer 页脚 二维码 邮箱' },
  { id: 'site-heroes', title: '栏目首屏与产品价值卡', category: '站点管理', path: '/settings/site?tab=pageHeroes', keywords: 'hero 横幅 产品 价值卡' },
  { id: 'site-stories', title: '客户成功故事', category: '站点管理', path: '/settings/site?tab=customerStories', keywords: 'stories 客户故事 案例' },
  { id: 'nav-main', title: '导航与页脚链接', category: '站点管理', path: '/settings/navigation?tab=main', keywords: 'nav 顶部导航 菜单' },
  { id: 'nav-mega', title: '数字供应链下拉菜单', category: '站点管理', path: '/settings/navigation?tab=mega', keywords: 'mega 下拉菜单 数字供应链' },
  { id: 'home-hero', title: '首页管理 - 首屏轮播', category: '首页管理', path: '/home?tab=hero', keywords: 'home hero 轮播 焦点图 banner' },
  { id: 'home-services', title: '首页管理 - 核心产品卡片', category: '首页管理', path: '/home?tab=services', keywords: 'home services 产品 卡片' },
  { id: 'home-features', title: '首页管理 - 数字供应链轮播', category: '首页管理', path: '/home?tab=features', keywords: 'home features 数字供应链 轮播' },
  { id: 'home-cases', title: '首页管理 - 标杆案例推荐', category: '首页管理', path: '/home?tab=cases', keywords: 'home cases 案例' },
  { id: 'home-customers', title: '首页管理 - 合作伙伴墙', category: '首页管理', path: '/home?tab=customers', keywords: 'home customers 合作伙伴 logo' },
  { id: 'home-news', title: '首页管理 - 最新动态推荐', category: '首页管理', path: '/home?tab=news', keywords: 'home news 新闻 动态' },
  { id: 'prod-list', title: '产品列表', category: '内容管理', path: '/contents/products', keywords: 'products 产品 列表' },
  { id: 'prod-new', title: '新建产品', category: '内容管理', path: '/contents/products/create', keywords: 'create new product 新建产品' },
  { id: 'case-list', title: '客户案例列表', category: '内容管理', path: '/contents/cases', keywords: 'cases 客户案例 列表' },
  { id: 'case-new', title: '新建客户案例', category: '内容管理', path: '/contents/cases/create', keywords: 'create new case 新建案例' },
  { id: 'news-list', title: '新闻列表', category: '内容管理', path: '/contents/news', keywords: 'news 新闻 动态 列表' },
  { id: 'news-new', title: '新建新闻', category: '内容管理', path: '/contents/news/create', keywords: 'create new news 发布动态' },
  { id: 'case-cust', title: '客户标识列表', category: '内容管理', path: '/contents/customers', keywords: 'customers 合作伙伴 客户标识 logo' },
  { id: 'cat-mgr', title: '内容分类管理', category: '内容管理', path: '/contents/categories', keywords: 'category 分类' },
  { id: 'services', title: '数字供应链专题页', category: '单页管理', path: '/pages/services', keywords: 'services 数字供应链 专题页 展示页' },
  { id: 'about-basic', title: '关于我们', category: '单页管理', path: '/pages/about?tab=basic', keywords: 'about 关于我们 简介 愿景 使命' },
  { id: 'about-offices', title: '关于我们 - 全国网点与地图', category: '单页管理', path: '/pages/about?tab=offices', keywords: 'about offices 分支机构 地图 工作地点' },
  { id: 'about-recruit', title: '关于我们 - 招贤纳士', category: '单页管理', path: '/pages/about?tab=recruit', keywords: 'about recruit careers 招贤纳士 招聘' },
  { id: 'contact', title: '联系我们', category: '单页管理', path: '/pages/contact', keywords: 'contact 联系我们 电话 邮箱 咨询开关' },
  { id: 'privacy', title: '隐私说明', category: '单页管理', path: '/pages/privacy', keywords: 'privacy 隐私说明 协议' },
  { id: 'media', title: '素材管理', category: '素材管理', path: '/media', keywords: 'media 素材 图片 视频 引用' },
  { id: 'leads', title: '咨询管理', category: '咨询管理', path: '/leads', keywords: 'leads 咨询 线索 客户', adminOnly: true },
  { id: 'ai-kb', title: '知识库文档', category: 'AI 智能体', path: '/ai/knowledge', keywords: 'ai kb 知识库 文档 切片 同步' },
  { id: 'ai-playground', title: '调教测试台', category: 'AI 智能体', path: '/ai/playground', keywords: 'ai playground 调教 测试 调试 问答' },
  { id: 'ai-logs', title: '访客需求池', category: 'AI 智能体', path: '/ai/logs', keywords: 'ai logs 访客 需求 未命中 日志 faq', adminOnly: true },
  { id: 'ai-settings', title: '智能体配置', category: 'AI 智能体', path: '/ai/settings', keywords: 'ai settings 智能体 配置 模型 模式' },
  { id: 'users', title: '账号管理', category: '系统管理', path: '/system/users', keywords: 'users 账号 管理员 编辑', adminOnly: true },
  { id: 'audit', title: '操作日志', category: '系统管理', path: '/system/audit-logs', keywords: 'audit logs 审计 日志', adminOnly: true },
  { id: 'pwd', title: '修改密码', category: '个人设置', path: '/profile/password', keywords: 'password 修改密码' },
]

const cmdOpen = ref(false)
const cmdQuery = ref('')
const cmdActiveIdx = ref(0)
const cmdInputRef = ref<HTMLInputElement | null>(null)

const filteredCommands = computed(() => {
  const q = cmdQuery.value.trim().toLowerCase()
  return ALL_COMMANDS.filter((item) => {
    if (item.adminOnly && !isAdmin.value) return false
    if (!q) return true
    return (
      item.title.toLowerCase().includes(q) ||
      item.category.toLowerCase().includes(q) ||
      item.keywords.toLowerCase().includes(q)
    )
  })
})

function openCommandPalette() {
  cmdOpen.value = true
  cmdQuery.value = ''
  cmdActiveIdx.value = 0
  window.setTimeout(() => {
    cmdInputRef.value?.focus()
  }, 50)
}

function runCommand(cmd: CmdAction) {
  cmdOpen.value = false
  router.push(cmd.path)
}

function handleKeydown(e: KeyboardEvent) {
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
    e.preventDefault()
    if (cmdOpen.value) cmdOpen.value = false
    else openCommandPalette()
    return
  }
  if (!cmdOpen.value) return
  if (e.key === 'Escape') {
    cmdOpen.value = false
  } else if (e.key === 'ArrowDown' && filteredCommands.value.length) {
    e.preventDefault()
    cmdActiveIdx.value = (cmdActiveIdx.value + 1) % filteredCommands.value.length
  } else if (e.key === 'ArrowUp' && filteredCommands.value.length) {
    e.preventDefault()
    cmdActiveIdx.value = (cmdActiveIdx.value - 1 + filteredCommands.value.length) % filteredCommands.value.length
  } else if (e.key === 'Enter' && filteredCommands.value[cmdActiveIdx.value]) {
    e.preventDefault()
    runCommand(filteredCommands.value[cmdActiveIdx.value])
  }
}

const breadcrumbs = computed(() => {
  const items: Array<{ title: string; path?: string }> = [{ title: '工作台', path: '/dashboard' }]
  if (route.path === '/dashboard') return items

  const path = route.path
  if (path === '/drafts') {
    items.push({ title: '草稿与版本' })
  } else if (path === '/preview/home' || path.startsWith('/preview/')) {
    items.push({ title: '实景预演工作台' })
  } else if (path === '/home') {
    items.push({ title: '首页管理', path: '/home' })
    const tabMap: Record<string, string> = {
      hero: '首屏焦点轮播',
      services: '核心产品卡片',
      features: '数字供应链轮播',
      cases: '标杆案例轮播',
      customers: '合作伙伴墙',
      news: '最新动态轮播',
    }
    const tab = (route.query.tab as string) || 'hero'
    if (tabMap[tab]) {
      items.push({ title: tabMap[tab] })
    }
  } else if (path.startsWith('/contents/products')) {
    items.push({ title: '产品', path: '/contents/products' })
    if (path.includes('/create') || path.includes('/new')) items.push({ title: '新建产品' })
    else if (path.includes('/edit')) items.push({ title: '编辑产品' })
  } else if (path.startsWith('/contents/cases')) {
    items.push({ title: '客户案例', path: '/contents/cases' })
    if (path.includes('/create') || path.includes('/new')) items.push({ title: '新建客户案例' })
    else if (path.includes('/edit')) items.push({ title: '编辑客户案例' })
  } else if (path.startsWith('/contents/news')) {
    items.push({ title: '新闻', path: '/contents/news' })
    if (path.includes('/create') || path.includes('/new')) items.push({ title: '新建新闻' })
    else if (path.includes('/edit')) items.push({ title: '编辑新闻' })
  } else if (path.startsWith('/contents/customers')) {
    items.push({ title: '客户标识', path: '/contents/customers' })
    if (path.includes('/create') || path.includes('/new')) items.push({ title: '新建客户标识' })
    else if (path.includes('/edit')) items.push({ title: '编辑客户标识' })
  } else if (path === '/contents/categories') {
    const type = route.query.type as string
    const catMap: Record<string, string> = {
      CASE: '客户案例分类',
      NEWS: '新闻分类',
    }
    if (type && catMap[type]) {
      items.push({ title: '内容分类', path: '/contents/categories' })
      items.push({ title: catMap[type] })
    } else {
      items.push({ title: '内容分类' })
    }
  } else if (path === '/pages/about') {
    items.push({ title: '关于我们', path: '/pages/about' })
    const aboutTabMap: Record<string, string> = {
      basic: '公司概况与企业文化',
      intro: '公司概况与企业文化',
      milestones: '发展历程时间轴',
      qualifications: '荣誉牌匾与资质证书',
      offices: '全国网点与地图',
      news: '新闻资讯联动',
      recruit: '招贤纳士与岗位',
      careers: '招贤纳士与岗位',
    }
    const tab = (route.query.tab as string) || 'basic'
    if (aboutTabMap[tab]) {
      items.push({ title: aboutTabMap[tab] })
    }
  } else if (path === '/pages/services') {
    items.push({ title: '数字供应链专题', path: '/pages/services' })
    if (typeof route.query.slug === 'string' && route.query.slug) {
      items.push({ title: route.query.slug })
    }
  } else if (path === '/pages/contact') {
    items.push({ title: '联系我们' })
  } else if (path === '/pages/privacy') {
    items.push({ title: '隐私说明' })
  } else if (path === '/settings/navigation') {
    items.push({ title: '导航与页脚链接', path: '/settings/navigation' })
    if (route.query.tab === 'mega') items.push({ title: '数字供应链下拉菜单' })
  } else if (path === '/settings/site') {
    items.push({ title: '全站设置' })
  } else if (path === '/media') {
    items.push({ title: '素材管理' })
  } else if (path === '/leads') {
    items.push({ title: '咨询管理' })
  } else if (path.startsWith('/ai/')) {
    items.push({ title: 'AI 智能体', path: '/ai/knowledge' })
    const aiTabMap: Record<string, string> = {
      '/ai/knowledge': '知识库文档',
      '/ai/playground': '调教测试台',
      '/ai/logs': '访客需求池',
      '/ai/settings': '智能体配置',
    }
    if (aiTabMap[path]) items.push({ title: aiTabMap[path] })
  } else if (path === '/system/users') {
    items.push({ title: '账号管理' })
  } else if (path === '/system/audit-logs') {
    items.push({ title: '操作日志' })
  } else if (path === '/profile/password') {
    items.push({ title: '修改密码' })
  } else if (route.meta.title) {
    items.push({ title: String(route.meta.title) })
  }

  return items
})

function handleResize() {
  isCollapse.value = window.innerWidth < 1024
}

onMounted(() => {
  handleResize()
  window.addEventListener('resize', handleResize)
  window.addEventListener('keydown', handleKeydown)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  window.removeEventListener('keydown', handleKeydown)
})

async function onMenuSelect(index: string) {
  if (index === '__logout__') {
    await onLogout()
    return
  }
  if (index.startsWith('/')) {
    await router.push(index)
  }
}

async function onLogout() {
  await logout()
  await router.replace('/login')
}
</script>

<template>
  <el-container class="admin-shell">
    <el-aside :width="isCollapse ? '64px' : '240px'" class="aside">
      <div class="brand" :class="{ 'is-collapsed': isCollapse }">
        <span class="brand__logo">鑫</span>
        <div v-show="!isCollapse" class="brand__text">
          <div class="brand__title">鑫链科技 · 官网中心</div>
          <div class="brand__sub">Xinlian Website CMS</div>
        </div>
      </div>

      <el-scrollbar class="menu-scroll">
        <el-menu
          :default-active="activeMenu"
          :unique-opened="true"
          :collapse="isCollapse"
          :collapse-transition="false"
          class="menu"
          @select="onMenuSelect"
        >
          <!-- 1. 工作台 -->
          <el-menu-item index="/dashboard">
            <el-icon>
              <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                <rect x="3" y="3" width="7" height="7"></rect>
                <rect x="14" y="3" width="7" height="7"></rect>
                <rect x="14" y="14" width="7" height="7"></rect>
                <rect x="3" y="14" width="7" height="7"></rect>
              </svg>
            </el-icon>
            <template #title>工作台</template>
          </el-menu-item>

          <!-- 2. 站点管理 -->
          <el-sub-menu index="site">
            <template #title>
              <el-icon>
                <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                  <rect x="3" y="3" width="18" height="18" rx="2"></rect>
                  <line x1="3" y1="9" x2="21" y2="9"></line>
                  <line x1="3" y1="16" x2="21" y2="16"></line>
                </svg>
              </el-icon>
              <span>站点管理</span>
            </template>
            <el-menu-item index="/settings/site">全站设置</el-menu-item>
            <el-menu-item index="/settings/navigation">导航与页脚链接</el-menu-item>
          </el-sub-menu>

          <!-- 3. 首页管理 -->
          <el-menu-item index="/home">
            <el-icon>
              <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                <path d="M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"></path>
                <polyline points="9 22 9 12 15 12 15 22"></polyline>
              </svg>
            </el-icon>
            <template #title>首页管理</template>
          </el-menu-item>

          <!-- 4. 内容管理 -->
          <el-sub-menu index="contents">
            <template #title>
              <el-icon>
                <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                  <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path>
                  <polyline points="14 2 14 8 20 8"></polyline>
                  <line x1="16" y1="13" x2="8" y2="13"></line>
                  <line x1="16" y1="17" x2="8" y2="17"></line>
                </svg>
              </el-icon>
              <span>内容管理</span>
            </template>
            <el-menu-item index="/contents/products">产品</el-menu-item>
            <el-menu-item index="/contents/cases">客户案例</el-menu-item>
            <el-menu-item index="/contents/news">新闻</el-menu-item>
            <el-menu-item index="/contents/customers">客户标识</el-menu-item>
            <el-menu-item index="/contents/categories">内容分类</el-menu-item>
          </el-sub-menu>

          <!-- 5. 单页管理 -->
          <el-sub-menu index="pages">
            <template #title>
              <el-icon>
                <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                  <path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"></path>
                  <path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"></path>
                </svg>
              </el-icon>
              <span>单页管理</span>
            </template>
            <el-menu-item index="/pages/services">数字供应链专题</el-menu-item>
            <el-menu-item index="/pages/about">关于我们</el-menu-item>
            <el-menu-item index="/pages/contact">联系我们</el-menu-item>
            <el-menu-item index="/pages/privacy">隐私说明</el-menu-item>
          </el-sub-menu>

          <!-- 6. 素材管理 -->
          <el-menu-item index="/media">
            <el-icon>
              <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                <rect x="3" y="3" width="18" height="18" rx="2" ry="2"></rect>
                <circle cx="8.5" cy="8.5" r="1.5"></circle>
                <polyline points="21 15 16 10 5 21"></polyline>
              </svg>
            </el-icon>
            <template #title>素材管理</template>
          </el-menu-item>

          <!-- 7. 咨询管理 -->
          <el-menu-item v-if="isAdmin" index="/leads">
            <el-icon>
              <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                <path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"></path>
              </svg>
            </el-icon>
            <template #title>咨询管理</template>
          </el-menu-item>

          <!-- 7.5 AI 智能体 -->
          <el-sub-menu index="ai">
            <template #title>
              <el-icon>
                <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                  <path d="M12 3a6 6 0 0 1 6 6v2a4 4 0 0 1 2 3.5V16a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3v-1.5A4 4 0 0 1 6 11V9a6 6 0 0 1 6-6z"></path>
                  <circle cx="9.5" cy="12.5" r="1"></circle>
                  <circle cx="14.5" cy="12.5" r="1"></circle>
                  <path d="M12 3V1"></path>
                </svg>
              </el-icon>
              <span>AI 智能体</span>
            </template>
            <el-menu-item index="/ai/knowledge">知识库文档</el-menu-item>
            <el-menu-item index="/ai/playground">调教测试台</el-menu-item>
            <el-menu-item v-if="isAdmin" index="/ai/logs">访客需求池</el-menu-item>
            <el-menu-item index="/ai/settings">智能体配置</el-menu-item>
          </el-sub-menu>

          <!-- 8. 系统管理 -->
          <el-sub-menu v-if="isAdmin" index="system">
            <template #title>
              <el-icon>
                <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                  <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path>
                  <circle cx="9" cy="7" r="4"></circle>
                </svg>
              </el-icon>
              <span>系统管理</span>
            </template>
            <el-menu-item index="/system/users">账号管理</el-menu-item>
            <el-menu-item index="/system/audit-logs">操作日志</el-menu-item>
          </el-sub-menu>

          <!-- 9. 个人设置 -->
          <el-sub-menu index="personal">
            <template #title>
              <el-icon>
                <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                  <circle cx="12" cy="7" r="4"></circle>
                  <path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"></path>
                </svg>
              </el-icon>
              <span>个人设置</span>
            </template>
            <el-menu-item index="/profile/password">修改密码</el-menu-item>
            <el-menu-item index="__logout__">退出登录</el-menu-item>
          </el-sub-menu>
        </el-menu>
      </el-scrollbar>
    </el-aside>

    <el-container class="main-container">
      <el-header class="header" height="60px">
        <div class="header__left">
          <button
            type="button"
            class="collapse-btn"
            :title="isCollapse ? '展开菜单' : '收起菜单'"
            :aria-label="isCollapse ? '展开侧边导航' : '收起侧边导航'"
            @click="isCollapse = !isCollapse"
          >
            <svg viewBox="0 0 24 24" width="20" height="20" stroke="currentColor" stroke-width="2" fill="none">
              <line x1="3" y1="12" x2="21" y2="12"></line>
              <line x1="3" y1="6" x2="21" y2="6"></line>
              <line x1="3" y1="18" x2="21" y2="18"></line>
            </svg>
          </button>

          <el-breadcrumb separator="/" class="breadcrumb">
            <el-breadcrumb-item
              v-for="(item, index) in breadcrumbs"
              :key="index"
              :to="item.path ? { path: item.path } : undefined"
            >
              {{ item.title }}
            </el-breadcrumb-item>
          </el-breadcrumb>
        </div>

        <div class="header__right">
          <!-- ⌘K 快捷指令入口 -->
          <button type="button" class="cmd-btn" title="全局快捷指令面板 Ctrl+K" @click="openCommandPalette">
            <span>快捷指令</span>
            <kbd>⌘K</kbd>
          </button>

          <button type="button" class="studio-launch-btn" @click="router.push('/preview/home')">
            实景预演工作台
          </button>

          <a href="/" target="_blank" rel="noopener noreferrer" class="site-link" title="在新窗口打开前台官网">
            <span>访问官网</span>
          </a>

          <div class="divider"></div>

          <div class="user-profile">
            <div class="avatar">{{ (current?.displayName || current?.username || 'A').charAt(0).toUpperCase() }}</div>
            <div class="user-info">
              <span class="user-name">{{ current?.displayName || current?.username }}</span>
              <span class="user-role" :class="current?.role === 'ADMIN' ? 'role-admin' : 'role-editor'">
                {{ current?.role === 'ADMIN' ? '管理员' : '编辑' }}
              </span>
            </div>
          </div>

          <div class="header-actions">
            <button type="button" class="icon-btn" title="修改密码" aria-label="修改密码" @click="router.push('/profile/password')">
              <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                <rect x="3" y="11" width="18" height="11" rx="2" ry="2"></rect>
                <path d="M7 11V7a5 5 0 0 1 10 0v4"></path>
              </svg>
            </button>
            <button type="button" class="icon-btn icon-btn--logout" title="退出登录" aria-label="退出登录" @click="onLogout">
              <svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" stroke-width="2" fill="none">
                <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"></path>
                <polyline points="16 17 21 12 16 7"></polyline>
                <line x1="21" y1="12" x2="9" y2="12"></line>
              </svg>
            </button>
          </div>
        </div>
      </el-header>

      <el-main class="main">
        <RouterView />
      </el-main>
    </el-container>

    <!-- 全局 ⌘K / Ctrl+K 命令面板 -->
    <el-dialog
      v-model="cmdOpen"
      title="全局快捷指令面板"
      width="580px"
      top="10vh"
      append-to-body
    >
      <div class="cmd-box">
        <input
          ref="cmdInputRef"
          v-model="cmdQuery"
          type="text"
          class="cmd-input"
          placeholder="输入关键词快速跳转页面或执行动作..."
        />
        <ul class="cmd-list">
          <li
            v-for="(cmd, idx) in filteredCommands"
            :key="cmd.id"
            class="cmd-item"
            :class="{ 'is-active': idx === cmdActiveIdx }"
            @mouseenter="cmdActiveIdx = idx"
            @click="runCommand(cmd)"
          >
            <span class="cmd-item__cat">{{ cmd.category }}</span>
            <span class="cmd-item__title">{{ cmd.title }}</span>
            <span class="cmd-item__go">↵ 直达</span>
          </li>
          <li v-if="filteredCommands.length === 0" class="cmd-empty">没有匹配的指令</li>
        </ul>
      </div>
    </el-dialog>
  </el-container>
</template>

<style scoped>
.admin-shell {
  height: 100vh;
  overflow: hidden;
}

.aside {
  background: var(--a-sidebar, #0d101b);
  color: var(--a-sidebar-text, #c9d1d9);
  display: flex;
  flex-direction: column;
  transition: width 0.25s ease;
  overflow: hidden;
}

.brand {
  height: 60px;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 0 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.brand.is-collapsed {
  justify-content: center;
  padding: 0;
}

.brand__logo {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: var(--a-brand, #2563eb);
  color: #ffffff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-weight: 800;
  font-size: 16px;
  flex: none;
}

.brand__title {
  font-size: 14px;
  font-weight: 700;
  color: #ffffff;
  line-height: 1.2;
}

.brand__sub {
  font-size: 11px;
  color: rgba(255, 255, 255, 0.48);
}

.menu-scroll {
  flex: 1;
}

.menu {
  border-right: none;
  background: transparent;
  --el-menu-bg-color: transparent;
  --el-menu-text-color: rgba(255, 255, 255, 0.72);
  --el-menu-hover-bg-color: rgba(255, 255, 255, 0.06);
  --el-menu-active-color: #ffffff;
}


.menu-category-header {
  padding: 16px 18px 6px;
  font-size: 11px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.08em;
  color: rgba(255, 255, 255, 0.36);
  user-select: none;
}

.custom-nav-label {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.custom-nav-badge {
  margin-left: 8px;
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 4px;
  background: rgba(167, 139, 250, 0.22);
  color: #c4b5fd;
  max-width: 90px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.main-container {
  background: var(--a-bg, #f4f6f9);
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.header {
  background: #ffffff;
  border-bottom: 1px solid var(--a-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 20px;
}

.header__left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.collapse-btn {
  border: none;
  background: transparent;
  color: var(--a-text-muted);
  cursor: pointer;
  padding: 6px;
  border-radius: 6px;
  display: flex;
}

.collapse-btn:hover {
  background: #f3f4f6;
}

.header__right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.cmd-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 5px 12px;
  border-radius: 8px;
  border: 1px solid var(--a-border);
  background: #f8f9fc;
  color: var(--a-text-muted);
  font-size: 12.5px;
  cursor: pointer;
}

.cmd-btn:hover {
  border-color: var(--a-brand);
  color: var(--a-brand);
}

.cmd-btn kbd {
  font-size: 11px;
  padding: 1px 5px;
  background: #eef1f6;
  border-radius: 4px;
}

.studio-launch-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 14px;
  border-radius: 8px;
  border: none;
  background: linear-gradient(135deg, #2563eb 0%, #1d4ed8 100%);
  color: #ffffff;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.25);
}

.site-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 13px;
  color: var(--a-text-muted);
  text-decoration: none;
  padding: 6px 10px;
  border-radius: 6px;
}

.site-link:hover {
  color: var(--a-brand);
  background: var(--a-brand-soft);
}

.divider {
  width: 1px;
  height: 20px;
  background: var(--a-border);
}

.user-profile {
  display: flex;
  align-items: center;
  gap: 10px;
}

.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: var(--a-brand-soft);
  color: var(--a-brand);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 13px;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 6px;
}

.user-name,
.username {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--a-text);
}

.user-role {
  font-size: 11px;
  padding: 2px 6px;
  border-radius: 4px;
  font-weight: 600;
}

.role-admin {
  background: var(--a-brand-soft);
  color: var(--a-brand);
}

.role-editor {
  background: #e0f2fe;
  color: #0284c7;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.icon-btn {
  border: none;
  background: transparent;
  color: var(--a-text-muted);
  cursor: pointer;
  padding: 6px;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.icon-btn--logout:hover {
  background: #fef2f2;
  color: #ef4444;
}

.main {
  padding: 20px 24px 32px;
  overflow-y: auto;
  flex: 1;
  min-height: 0;
}

/* 命令面板样式 */
.cmd-input {
  width: 100%;
  height: 42px;
  padding: 0 14px;
  border-radius: 10px;
  border: 1px solid var(--a-border);
  font-size: 14px;
  outline: none;
  margin-bottom: 12px;
}

.cmd-input:focus {
  border-color: var(--a-brand);
}

.cmd-list {
  list-style: none;
  margin: 0;
  padding: 0;
  max-height: 340px;
  overflow-y: auto;
}

.cmd-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 8px;
  cursor: pointer;
}

.cmd-item.is-active {
  background: #eff6ff;
}

.cmd-item__cat {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 4px;
  background: #eef1f6;
  color: #5f6470;
  font-weight: 600;
}

.cmd-item__title {
  flex: 1;
  font-size: 13.5px;
  font-weight: 500;
}

.cmd-item__go {
  font-size: 12px;
  color: var(--a-brand);
}

.cmd-empty {
  padding: 24px;
  text-align: center;
  color: var(--a-text-muted);
}
</style>
