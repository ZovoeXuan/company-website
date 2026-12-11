export const XINLIAN_TOP_NAV_DEFAULT = [
  { key: 'nav-home', label: '首页', enabled: true, sortOrder: 10, link: { type: 'PAGE', pageCode: 'HOME' }, children: [] },
  { key: 'nav-services', label: '数字供应链服务', enabled: true, sortOrder: 20, link: { type: 'NONE' }, children: [] },
  { key: 'nav-cases', label: '客户案例', enabled: true, sortOrder: 40, link: { type: 'PAGE', pageCode: 'CASES' }, children: [] },
  { key: 'nav-news', label: '新闻中心', enabled: true, sortOrder: 50, link: { type: 'PAGE', pageCode: 'NEWS' }, children: [] },
  { key: 'nav-about', label: '关于我们', enabled: true, sortOrder: 60, link: { type: 'PAGE', pageCode: 'ABOUT' }, children: [] },
]

export const XINLIAN_MEGA_COLUMNS_DEFAULT = [
  {
    title: '打造数字供应链体系',
    url: '/services/supply-chain',
    items: [
      { label: '顶层方案设计', path: '/services/top-design', tag: '', isVideo: false, videoUrl: '', videoTitle: '' },
      { label: '端到端落地实施', path: '/services/paperless', tag: '', isVideo: false, videoUrl: '', videoTitle: '' },
    ],
  },
  {
    title: '全链路可视化协同服务',
    url: '/services/visual',
    items: [
      { label: '多源物联感知', path: '/services/iot-sensing', tag: '', isVideo: false, videoUrl: '', videoTitle: '' },
      { label: '在途可视化跟踪', path: '/services/in-transit-tracking', tag: '', isVideo: false, videoUrl: '', videoTitle: '' },
    ],
  },
  {
    title: '企业级数智化经营底座',
    url: '/services/digitization',
    items: [
      { label: '设备运行与能耗监测', path: '/services/energy-monitoring', tag: '', isVideo: false, videoUrl: '', videoTitle: '' },
      { label: '经营数据化决策', path: '/services/data-decision', tag: '', isVideo: false, videoUrl: '', videoTitle: '' },
    ],
  },
]

export const XINLIAN_PRODUCTS_BADGES_DEFAULT = [
  { key: 'smart', label: '智能' },
  { key: 'collab', label: '协同' },
  { key: 'efficient', label: '高效' },
  { key: 'integrated', label: '一体化' },
]

export const XINLIAN_PRODUCTS_VALUE_CARDS_DEFAULT = [
  { key: 'omni-collab', title: '全渠道协同', description: '企业上下游与多源设备互联互通' },
  { key: 'standard', title: '统一运作标准', description: '业务可持续，数字化模式可复制' },
  { key: 'multi-scene', title: '多场景适用', description: '港区物流、仓储调度、工业质检' },
  { key: 'fast-deploy', title: '快速落地', description: '支持模块化组合与轻量化快速部署' },
]

export const XINLIAN_PAGE_HEROES_DEFAULT = {
  news: {
    title: '新闻中心',
    subtitle: '珠海鑫链科技企业动态、项目交付复盘、技术创新与行业合作进展。',
    eyebrow: 'NEWSROOM',
    bgType: 'default' as const,
    bgImage: '',
    bgVideo: '',
    overlayOpacity: 0.55,
  },
  cases: {
    title: '政企与产业标杆案例',
    subtitle: '涵盖港口物流、城市公共环卫、半导体产线、家电声纹质检与化工设备监测的真实项目成果。',
    eyebrow: 'CUSTOMER STORIES',
    bgType: 'default' as const,
    bgImage: '',
    bgVideo: '',
    overlayOpacity: 0.55,
  },
  products: {
    title: '供应链数字化管理系统与物联网产品',
    subtitle: '覆盖客商管理、订单接入、运输调度、仓库堆场、业财结算与工业传感 AI 质检全场景',
    eyebrow: 'PRODUCTS',
    bgType: 'default' as const,
    bgImage: '',
    bgVideo: '',
    overlayOpacity: 0.55,
  },
  solutions: {
    title: '行业解决方案',
    subtitle: '围绕港口货代、制造工厂、危化园区与城市服务场景的数字化实践方案。',
    eyebrow: 'SOLUTIONS',
    bgType: 'default' as const,
    bgImage: '',
    bgVideo: '',
    overlayOpacity: 0.55,
  },
}

export const XINLIAN_CUSTOMER_STORIES_DEFAULT = [
  {
    quote: '打通订单、库存、调度、财务全流程数据后，业务数据实现 100% 线上化，审批节点减少 35%，管理看板一目了然。',
    author: '珠海港环通供应链项目成果总结',
    company: '珠海港环通',
    logoText: '珠海港环通',
    coverUrl: '/images/factory.jpg',
    videoUrl: '',
  },
  {
    quote: '面向香港 6000 余名环卫工人定制融合定位与智能工单平台，并于 2024 年 6 月 30 日如期投用，实时掌握在岗人员与派单回传。',
    author: '香港公共环卫融合定位项目团队',
    company: '香港庄臣 / 公共环卫',
    logoText: '香港公共环卫',
    coverUrl: '/images/device.jpg',
    videoUrl: '',
  },
  {
    quote: '为台湾高雄日月光 600 名产线工作人员配置智能定位手表，自动核对员工在岗与任务负荷，完成工单就近派发与现场回执。',
    author: '半导体产线工单协同项目组',
    company: '台湾高雄日月光集团',
    logoText: '日月光集团',
    coverUrl: '/images/dashboard.jpg',
    videoUrl: '',
  },
  {
    quote: '依托骨传导与超声传感器结合 AI 声纹大模型，在格力、美的产线验证中替代人工听音质检与昂贵静音室。',
    author: 'AI 声纹质检研发团队',
    company: '格力 / 美的产线验证',
    logoText: 'AI 声纹质检',
    coverUrl: '/images/chemical.jpg',
    videoUrl: '',
  },
]

export const XINLIAN_HOME_SERVICES_GROUPS_DEFAULT = [
  {
    key: 'grp-1',
    sortOrder: 10,
    title: '客户与订单货代协同',
    tag: '客商档案 / 委托单 / 门户下单',
    description: '统一维护客户、车队、仓储供应商与货品资料，支持内贸及外贸进出口拖车报关订单自动拆分与全流程追踪。',
    layout: 'left' as const,
    imageMediaId: null,
    contentType: 'PRODUCT' as const,
    contentIds: [] as number[],
    moreLink: null,
  },
  {
    key: 'grp-2',
    sortOrder: 20,
    title: '智慧仓储与运输调度',
    tag: '库位一张图 / PDA / 司机短信端',
    description: '兼容普货仓库、危化品清单与集装箱堆场管理，联动车队 Web 工作台与免安装短信 H5 司机端高效配载。',
    layout: 'right' as const,
    imageMediaId: null,
    contentType: 'PRODUCT' as const,
    contentIds: [] as number[],
    moreLink: null,
  },
  {
    key: 'grp-3',
    sortOrder: 30,
    title: '物流业财一体结算',
    tag: '应收台账 / 发票 / 多维毛利',
    description: '按合同规则自动汇总每票物流服务费与成本流水，支持客户 H5 在线对账、发票台账追踪与合同到期预警。',
    layout: 'left' as const,
    imageMediaId: null,
    contentType: 'PRODUCT' as const,
    contentIds: [] as number[],
    moreLink: null,
  },
  {
    key: 'grp-4',
    sortOrder: 40,
    title: '工业物联与 AI 声纹质检',
    tag: 'W300 手表 / 工业传感 / AI 模型',
    description: '整合 W300 融合定位手表、温振液位传感器与骨传导 AI 声纹大模型，服务城市环卫、半导体产线及电机质检。',
    layout: 'right' as const,
    imageMediaId: null,
    contentType: 'PRODUCT' as const,
    contentIds: [] as number[],
    moreLink: null,
  },
]

export const XINLIAN_HOME_FEATURES_DEFAULT = [
  {
    key: 'feat-1',
    sortOrder: 10,
    title: '打造数字供应链体系',
    description:
      '结合对产业业务的深刻理解，提供从信息系统顶层设计、管理咨询、系统集成开发到持续运维的端到端交付能力，帮助企业达成降本增效发展目标。',
    buttonText: '了解更多',
    imageMediaId: null,
    imageUrl: '/images/hm2-slide-1.jpg',
    link: { type: 'PAGE', pageCode: 'SERVICE_SUPPLY_CHAIN' },
  },
  {
    key: 'feat-2',
    sortOrder: 20,
    title: '全链路可视化协同服务',
    description:
      '围绕港区堆场库位一张图、全域运营数据大屏及 W300 融合定位工单系统，打通订单、库存、车辆与外勤现场状态，实现核心流程实时透明管控。',
    buttonText: '了解更多',
    imageMediaId: null,
    imageUrl: '/images/hm2-slide-2.png',
    link: { type: 'PAGE', pageCode: 'SERVICE_VISUAL' },
  },
  {
    key: 'feat-3',
    sortOrder: 30,
    title: '工业物联网与 AI 数智化底座',
    description:
      '接入工业传感器与骨传导声纹采集终端，携手腾讯云、百度智能云与华发集团推进大模型、数字人及珠海「云上智城」特种设备安全检测应用。',
    buttonText: '了解更多',
    imageMediaId: null,
    imageUrl: '/images/hm2-slide-3.jpg',
    link: { type: 'PAGE', pageCode: 'SERVICE_DIGITIZATION' },
  },
]

export const XINLIAN_CONTACT_DEFAULT = {
  title: '联系我们',
  companyName: '珠海鑫链科技有限公司',
  description: '聚焦智慧供应链、工业物联网、AI 视觉大模型与数字化综合安全领域，欢迎预约系统演示与项目交流。',
  formTitle: '预约产品演示与方案咨询',
  successText: '感谢您的留言，鑫链科技项目顾问将在 1 个工作日内与您联系。',
  formEnabled: true,
  smsVerifyEnabled: false,
  phone: '0756-8888688',
  email: 'contact@xinlian-tech.com',
  address: '广东省珠海市香洲区富力优派广场 F 栋 2708',
  serviceHours: '工作日 09:00 - 18:00',
  hours: '工作日 09:00 - 18:00',
  mapUrl: '',
  qrLabel: '扫码添加业务微信',
}

export const XINLIAN_PRIVACY_HTML_DEFAULT = `<h2>一、信息收集范围与目的</h2>
<p>当您在珠海鑫链科技有限公司官方网站提交「预约演示 / 方案咨询 / 联系我们」表单时，我们仅收集您主动填写的联系人姓名、联系电话、企业名称及需求说明，用于：</p>
<ul>
  <li>安排对应行业的供应链数字化顾问或物联网技术工程师与您联系；</li>
  <li>为您提供供应链数字化管理系统演示、声纹质检或定位方案沟通；</li>
  <li>持续完善网站体验与客户需求响应效率。</li>
</ul>
<h2>二、信息存储、保护与使用规范</h2>
<p>您的联系方式在传输及存储环节均采取加密与权限隔离措施，仅授权项目顾问可在操作审计记录下查阅跟进。未经您的明确授权，珠海鑫链科技有限公司不会向无关第三方出售、出租或共享您的个人及企业信息。</p>
<h2>三、您的权利与联系方式</h2>
<p>如需查询、更正或删除您此前提交的咨询信息，可通过官网公示的服务热线或官方邮箱 <strong>contact@xinlian-tech.com</strong> 与我们联系处理，或致函广东省珠海市香洲区富力优派广场 F 栋 2708。</p>`

export const XINLIAN_ABOUT_OFFICES_DEFAULT = [
  {
    city: '珠海总部及研发中心',
    phone: '0756-8888688',
    address: '广东省珠海市香洲区富力优派广场 F 栋 2708',
    image: '/images/hm2-slide-3.jpg',
    mapX: 68,
    mapY: 81,
    landmark: '香洲核心科创办公区',
    riverLabel: '前山河水道',
    roads: ['九洲大道', '明珠南路', '人民西路'],
  },
  {
    city: '大湾区项目交付中心',
    phone: '0756-8888688',
    address: '服务珠海高栏港区、华发集团与香港公共环卫数字化项目交付',
    image: '/images/hm2-slide-1.jpg',
    mapX: 72,
    mapY: 83,
    landmark: '粤港澳大湾区港口与城市群',
    riverLabel: '珠江口湾区',
    roads: ['高栏港高速', '港珠澳大桥', '广珠西线'],
  },
]

export const XINLIAN_ABOUT_QUALIFICATIONS_DEFAULT = [
  { name: '国家高新技术企业', description: '广东省高新技术企业认证', mediaId: null },
  { name: '软件企业认证与核心软著', description: '围绕物联网调度、仓储物流与 AI 质检累计沉淀知识产权', mediaId: null },
  { name: '《特种机电设备智能安全监测与预警技术规范》参编单位', description: '参与起草工业与特种机电设备安全预警行业标准', mediaId: null },
  { name: '《车辆自动调度控制系统技术标准》参编单位', description: '参与制定园区与厂内运输车辆智能调度技术标准', mediaId: null },
  { name: '华为核心合作伙伴认证', description: '携手华为主办大湾区智慧安防论坛并与政企项目协同交付', mediaId: null },
  { name: '腾讯云与百度智能云生态伙伴', description: '获得腾讯云官方项目确认函，并共同推进 AI 大模型行业落地', mediaId: null },
]
