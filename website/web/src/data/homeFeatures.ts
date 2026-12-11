export interface HomeFeatureSubItem {
  label: string
  path: string
  tag?: string
}

export interface HomeFeatureItem {
  key: string
  title: string
  description: string
  buttonText: string
  url: string
  image: string
  imageAlt: string
  subItems: HomeFeatureSubItem[]
}

/**
 * 顶部导航「产品」下拉面板与首页垂直轮播模块共享的数据源。
 * 后续只需在此数组继续追加条目，顶部菜单栏列数与首页轮播项会同步扩展。
 */
export const HOME_FEATURE_ITEMS: HomeFeatureItem[] = [
  {
    key: 'feature-1',
    title: '打造数字供应链体系',
    description:
      '基于对产业业务的深刻理解，提供从顶层方案设计到快速落地实施的端到端数字化能力，依托战略伙伴级资源匹配与响应机制，助力企业打通上下游信息流与业务流，实现全链路协同增效。',
    buttonText: '了解更多',
    url: '/services/supply-chain',
    image: '/images/hm2-slide-1.jpg',
    imageAlt: '打造数字供应链体系',
    subItems: [
      { label: '顶层方案设计', path: '/services/top-design' },
      { label: '端到端落地实施', path: '/services/paperless' },
    ],
  },
  {
    key: 'feature-2',
    title: '全链路可视化协同服务',
    description:
      '融合工业物联网感知、多源数据采集与实时预警管控技术，实现从源头调度、在途追踪到终端交付的全过程透明可视，让关键环节状态随时可查、异常风险提前干预。',
    buttonText: '了解更多',
    url: '/services/visual',
    image: '/images/hm2-slide-2.png',
    imageAlt: '全链路可视化协同服务',
    subItems: [
      { label: '多源物联感知', path: '/services/iot-sensing' },
      { label: '在途可视化跟踪', path: '/services/in-transit-tracking' },
    ],
  },
  {
    key: 'feature-3',
    title: '企业级数智化经营底座',
    description:
      '立足实体产业与现代供应链服务场景，将设备运行、能耗监测与业务履约数据深度沉淀为可复用的数字资产，为企业精细化运营管理与长期战略决策提供坚实支撑。',
    buttonText: '了解更多',
    url: '/services/digitization',
    image: '/images/hm2-slide-3.jpg',
    imageAlt: '企业级数智化经营底座',
    subItems: [
      { label: '设备运行与能耗监测', path: '/services/energy-monitoring' },
      { label: '经营数据化决策', path: '/services/data-decision' },
    ],
  },
]
