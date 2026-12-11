export type SupplyChainSlug =
  | 'supply-chain'
  | 'top-design'
  | 'paperless'
  | 'visual'
  | 'iot-sensing'
  | 'in-transit-tracking'
  | 'digitization'
  | 'energy-monitoring'
  | 'data-decision'

export type SupplyChainHeroStyle = 'management' | 'paperless' | 'visual' | 'digitization'

export type SupplyChainIconName =
  | 'smart'
  | 'synergy'
  | 'efficient'
  | 'integration'
  | 'dependable'
  | 'safety'
  | 'eco'
  | 'deploy'
  | 'omni-channel'
  | 'standard'
  | 'multi-scene'
  | 'fast-deploy'
  | 'pain-slow'
  | 'pain-cost'
  | 'pain-archive'
  | 'pain-trace'
  | 'pain-dispatch'
  | 'pain-lag'
  | 'pain-control'
  | 'pain-sensor'
  | 'pain-verify'
  | 'pain-kpi'
  | 'data-trust'
  | 'cost-save'
  | 'biz-value'
  | 'val-cost'
  | 'val-safe'
  | 'val-cycle'
  | 'val-search'
  | 'val-open'
  | 'adv-legal'
  | 'adv-evidence'
  | 'adv-security'
  | 'adv-team'

export interface SupplyChainHeroBadge {
  icon: SupplyChainIconName
  label: string
}

export interface SupplyChainHeroConfig {
  title: string
  subtitle?: string
  badges?: SupplyChainHeroBadge[]
  note?: string
  ctaText: string
  ctaMarginTop?: number
  image: string
  imageAlt?: string
}

export interface SupplyChainCardItem {
  icon: SupplyChainIconName
  title: string
  description?: string
  bullets?: string[]
}

export interface SupplyChainCardGridConfig {
  variant: '4-flat' | '4-pain' | '6-pain' | '3-flat'
  heading?: string
  items: SupplyChainCardItem[]
}

export interface SupplyChainOverviewBanner {
  heading: string
  lines: string[]
  image: string
  imageAlt?: string
}

export interface SupplyChainSplitSection {
  title: string
  lines: string[]
  image: string
  imageAlt?: string
  bg: 'gray' | 'white'
  imageSide: 'left' | 'right'
}

export interface SupplyChainValueItem {
  icon: SupplyChainIconName
  title: string
  lines: string[]
}

export interface SupplyChainValueGrid5Config {
  heading: string
  items: SupplyChainValueItem[]
}

export interface SupplyChainAdvantageItem {
  icon: SupplyChainIconName
  title: string
  description: string
}

export interface SupplyChainAdvantagesListConfig {
  heading: string
  items: SupplyChainAdvantageItem[]
}

export interface SupplyChainPageConfig {
  slug: string
  pageTitle: string
  seoDescription: string
  heroStyle: SupplyChainHeroStyle
  hero: SupplyChainHeroConfig
  cardGrid: SupplyChainCardGridConfig
  overviewBanner?: SupplyChainOverviewBanner
  listMode: 'bullets' | 'paragraphs'
  splits: SupplyChainSplitSection[]
  valueGrid5?: SupplyChainValueGrid5Config
  advantagesList?: SupplyChainAdvantagesListConfig
}

export const SUPPLY_CHAIN_PAGES: Record<string, SupplyChainPageConfig> = {
  'supply-chain': {
    slug: 'supply-chain',
    pageTitle: '打造数字供应链体系',
    seoDescription:
      '打造数字供应链体系，提供从顶层方案设计到全栈数字化协同能力，打通多源物联接入、能耗管控、订单流转、可视化追踪与智能结算全链路。',
    heroStyle: 'management',
    hero: {
      title: '打造数字供应链体系',
      subtitle: '提升全链运作效率，打破企业与上下游协同壁垒',
      badges: [
        { icon: 'smart', label: '智能' },
        { icon: 'synergy', label: '协同' },
        { icon: 'efficient', label: '高效' },
        { icon: 'integration', label: '一体化' },
      ],
      note: '支持按业务场景灵活组合与全栈部署',
      ctaText: '立即体验',
      image: '/images/dashboard.jpg',
      imageAlt: '打造数字供应链体系全景工作台',
    },
    cardGrid: {
      variant: '4-flat',
      items: [
        {
          icon: 'omni-channel',
          title: '全渠道协同',
          description: '企业上下游与多源设备互联互通',
        },
        {
          icon: 'standard',
          title: '统一运作标准',
          description: '业务可持续，数字化模式可复制',
        },
        {
          icon: 'multi-scene',
          title: '多场景适用',
          description: '设备接入、能耗监测、供应链协同',
        },
        {
          icon: 'fast-deploy',
          title: '快速落地',
          description: '支持模块化组合与轻量化快速部署',
        },
      ],
    },
    listMode: 'bullets',
    splits: [
      {
        title: '全流程覆盖 产业数智协同',
        lines: [
          '贯通采购寻源、生产计划、仓储调度、在途流转与终端交付全业务链条，消除跨部门信息壁垒',
          '连接核心企业、供应商、仓储中心与承运伙伴，构建多方实时在线、高效响应的数字协同网络',
        ],
        image: '/images/dashboard.jpg',
        imageAlt: '全流程覆盖与产业数智协同',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '多源物联接入，设备即插即用',
        lines: [
          '标准化接入工业网关、PLC、智能电表、温湿度传感器及车载终端等多源异构硬件设备',
          '原生兼容 Modbus、OPC UA、MQTT、JT/T 808 等主流工业与物联通信协议，大幅缩短联调周期',
          '支持云端远程下发采集策略与设备在线诊断，实现大规模现场终端即插即用与统一运维',
        ],
        image: '/images/device.jpg',
        imageAlt: '多源物联接入与设备即插即用',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '实时健康评估与能耗精细管控',
        lines: [
          '全天候采集关键产线与园区机电设备运行状态参数，基于趋势模型提前预警潜在故障隐患',
          '按厂区、车间、产线与工序多维度分项计量水电气热消耗，精准定位异常空载与高耗能环节',
          '联动业务排产与峰谷用能策略输出优化建议，持续降低单位产值能耗与综合运维成本',
        ],
        image: '/images/factory.jpg',
        imageAlt: '实时健康评估与能耗精细管控',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '业务订单数字化流转，高效协同',
        lines: [
          '订单创建、审核、拆合单、智能派发与变更全流程线上闭环，告别手工台账与重复核对',
          '依据作业能力、库存分布与时效要求自动匹配最优执行资源，实时推送工单至协作端',
          '关键节点状态变更自动同步上下游关联方，大幅压缩订单响应周期与沟通损耗',
        ],
        image: '/images/data.jpg',
        imageAlt: '业务订单数字化流转与高效协同',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '在途与现场全过程可视化追踪',
        lines: [
          '融合卫星定位、园区电子围栏与现场传感数据，一屏掌握生产备货、装卸作业与在途轨迹动态',
          '针对超时滞留、路线偏离、温湿度越限等异常事件秒级触发分级告警，支撑主动干预处理',
          '支持客户与合作方按授权自助查看履约进度，显著增强交付确定性与服务透明度',
        ],
        image: '/images/electronics.jpg',
        imageAlt: '在途与现场全过程可视化追踪',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '智能对账结算，提升核算效率',
        lines: [
          '内置灵活的多维计费引擎，依据合同条款、实际作业量与附加服务自动计算应收应付明细',
          '自动关联合同单价、电子签收凭证与异常扣款记录，快速校验差异项，缩短跨企业对账周期',
          '一键生成标准化结算账单并无缝对接财务与开票系统，真正实现业财数据同源闭环',
        ],
        image: '/images/chemical.jpg',
        imageAlt: '智能对账结算提升核算效率',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '电子单据与知识资产统一沉淀',
        lines: [
          '计划单、派工单、出入库单、巡检记录及电子回单全量云端结构化归档，秒级精准检索调阅',
          '全流程记录操作主体、时间戳与现场影像凭证，构建满足内控审计与合规监管的数字证据链',
          '沉淀行业标准作业模板与异常处置知识库，将一线运营经验转化为可持续复用的组织资产',
        ],
        image: '/images/water.jpg',
        imageAlt: '电子单据与知识资产统一沉淀',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '开放标准接口，无缝融入现有系统',
        lines: [
          '提供高可用 OpenAPI 接口网关与事件驱动 Webhook 机制，保障跨系统实时双向数据互通',
          '预置与主流 ERP、MES、WMS、TMS、OA 及财务管理软件的标准适配器，保护企业既有信息化投资',
          '支持公有云 SaaS、混合云及私有化容器集群部署，随企业业务规模演进平滑弹性扩展',
        ],
        image: '/images/hero.jpg',
        imageAlt: '开放标准接口无缝融入现有系统',
        bg: 'white',
        imageSide: 'left',
      },
    ],
  },

  paperless: {
    slug: 'paperless',
    pageTitle: '端到端落地实施与无纸化协同',
    seoDescription:
      '端到端落地实施与全流程无纸化协同方案，覆盖方案签约、数字工单、移动签收核验、电子凭证自动归档与自动化财务结算闭环。',
    heroStyle: 'paperless',
    hero: {
      title: '端到端落地实施 全流程无纸化',
      badges: [
        { icon: 'dependable', label: '有效力' },
        { icon: 'efficient', label: '高效' },
        { icon: 'safety', label: '安全' },
        { icon: 'eco', label: '环保' },
        { icon: 'deploy', label: '易落地' },
      ],
      ctaText: '立即体验',
      ctaMarginTop: 100,
      image: '/images/data.jpg',
      imageAlt: '端到端落地实施与全流程无纸化协同',
    },
    cardGrid: {
      variant: '4-pain',
      heading: '传统落地与纸质协同之痛',
      items: [
        {
          icon: 'pain-slow',
          title: '效率低',
          bullets: [
            '信息传输慢，跨部门交互效率低',
            '线下流转、审批周期长，拉长项目交付与回款周期',
          ],
        },
        {
          icon: 'pain-cost',
          title: '成本高',
          bullets: [
            '纸质打印、流转、归档人力成本高',
            '多角色反复核对，隐性管理损耗大',
          ],
        },
        {
          icon: 'pain-archive',
          title: '保管难',
          bullets: [
            '纸质单据易污损、丢失，历史记录检索困难',
            '现场签收与巡检记录难校验，存在代签漏签风险',
          ],
        },
        {
          icon: 'pain-trace',
          title: '追溯难',
          bullets: [
            '异常纠纷事后取证慢，缺乏完整证据链',
            '环节状态断层，难以支撑审计与合规复盘',
          ],
        },
      ],
    },
    listMode: 'bullets',
    splits: [
      {
        title: '顶层方案与合同报价线上化',
        lines: [
          '基于标准化业务模板在线完成方案编制、计费规则配置与合同审批，流转进度实时可视',
          '支持上下游伙伴在线核对报价并完成实名电子签署，省去纸质邮寄流转，加速项目启动落地',
        ],
        image: '/images/dashboard.jpg',
        imageAlt: '顶层方案与合同报价线上化',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '业务订单与工单全链路数字化',
        lines: [
          '从业务委托、计划排程到现场派工全程由数字单据驱动，源头数据一次采集、多环节自动复用',
          '内部团队与外部承接方按权限实时同步最新执行指令，彻底消除纸质单据传递滞后与人工抄录差错',
        ],
        image: '/images/factory.jpg',
        imageAlt: '业务订单与工单全链路数字化',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '移动端无纸化交付与签收核验',
        lines: [
          '支持移动终端扫码验货、现场拍照取证、地理位置校验与实名电子签章，严防冒签、代签与漏签',
          '遇到数量差异或外观异常可当场在线登记并触发多方确认流程，权责界定清晰高效',
        ],
        image: '/images/device.jpg',
        imageAlt: '移动端无纸化交付与签收核验',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '电子回单与执行凭证自动归档',
        lines: [
          '现场签署完成后电子回单与巡检凭证毫秒级回传云端，免去人工催单、扫描录入与装订成本',
          '按客户、项目、批次、时间等多维标签自动构建数字档案库，支持随时随地秒级检索与批量导出',
          '采用防篡改加密存储与异地容灾备份机制，彻底告别纸质档案受潮损毁与场地占用困扰',
        ],
        image: '/images/electronics.jpg',
        imageAlt: '电子回单与执行凭证自动归档',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '自动化对账与财务结算闭环',
        lines: [
          '凭借实时归档的电子交付凭证自动触发应收应付核算，系统智能比对履约数据与合同费率生成账单',
          '支持上下游在线协同确权并直连开票与资金结算流程，显著缩短回款周期，提升资金周转效率',
        ],
        image: '/images/chemical.jpg',
        imageAlt: '自动化对账与财务结算闭环',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
    valueGrid5: {
      heading: '端到端无纸化落地的核心价值',
      items: [
        {
          icon: 'val-cost',
          title: '降低综合成本',
          lines: ['减少纸质耗材与人工录入', '综合协作成本显著下降'],
        },
        {
          icon: 'val-safe',
          title: '交付安全可控',
          lines: ['实名核验与位置留痕', '规避错签漏签风险'],
        },
        {
          icon: 'val-cycle',
          title: '缩短回款周期',
          lines: ['电子凭证实时回传', '加速对账结算流转'],
        },
        {
          icon: 'val-search',
          title: '查阅检索便捷',
          lines: ['全量单据云端沉淀', '随时随地秒级调取'],
        },
        {
          icon: 'val-open',
          title: '开放式易落地',
          lines: ['低门槛轻量化部署', '平滑兼容既有业务流'],
        },
      ],
    },
    advantagesList: {
      heading: '端到端实施的核心保障优势',
      items: [
        {
          icon: 'adv-legal',
          title: '符合电子签名与合规规范',
          description:
            '严格遵循《电子签名法》与行业监管标准，结合权威 CA 数字证书与可信时间戳技术，确保每一份电子单据真实有效、不可抵赖。',
        },
        {
          icon: 'adv-evidence',
          title: '全链路数字化证据流服务',
          description:
            '串联企业实名认证、业务派单、在途轨迹、现场影像与终端签署全环节操作日志，形成完整闭合、随时可验的数字化证据链。',
        },
        {
          icon: 'adv-security',
          title: '金融级安全加密与权限保障',
          description:
            '通信传输与云端存储全程高强度加密，配合细粒度组织角色权限隔离、敏感字段脱敏与多副本容灾架构，严密守护核心商业资产。',
        },
        {
          icon: 'adv-team',
          title: '方法论沉淀与专职实施团队护航',
          description:
            '依托深耕行业的标准化实施蓝图与专职交付顾问团队，提供业务调研、系统集成、试点上线到上下游推广赋能的全周期落地陪跑。',
        },
      ],
    },
  },

  visual: {
    slug: 'visual',
    pageTitle: '全链路可视化协同服务',
    seoDescription:
      '全链路物联感知与在途可视化跟踪服务，基于工业物联网网关与多源传感终端，实现设备状态、作业节点、在途轨迹与微环境全程透明可控。',
    heroStyle: 'visual',
    hero: {
      title: '全链路物联感知、可视化跟踪',
      subtitle: '全景视角，为企业运营与供应链开启“千里眼”',
      ctaText: '预约演示',
      image: '/images/hm2-slide-2.png',
      imageAlt: '全链路物联感知与可视化跟踪中心',
    },
    cardGrid: {
      variant: '6-pain',
      heading: '行业痛点',
      items: [
        {
          icon: 'pain-dispatch',
          title: '接入调度效率低',
          description: '多源终端标准不一，人工排程与现场协调繁琐，调度响应滞后',
        },
        {
          icon: 'pain-lag',
          title: '状态查验难、信息滞后',
          description: '依赖电话与群消息层层追问，关键作业与在途节点反馈不及时',
        },
        {
          icon: 'pain-control',
          title: '过程管控弱、时效难保障',
          description: '执行过程缺乏实时监控抓手，延误与偏离风险难以及时干预',
        },
        {
          icon: 'pain-sensor',
          title: '环境与能耗波动难察觉',
          description: '温湿度、震动及设备异常能耗缺乏连续感知，易引发品质与能源损耗',
        },
        {
          icon: 'pain-verify',
          title: '交付核验不透明',
          description: '到场交接与签收缺乏客观物联留痕，异常争议定责取证困难',
        },
        {
          icon: 'pain-kpi',
          title: '多方协作考核缺依据',
          description: '缺乏真实完整的全过程履约数据沉淀，难以开展客观量化评估',
        },
      ],
    },
    overviewBanner: {
      heading: '全链路物联与业务流转全程可视化、可控化、可追溯',
      lines: [
        '基于工业物联网网关、多源传感终端与云端协同引擎，打通作业现场与在途全环节',
        '实时采集位置、状态、温湿度与能耗数据，异常秒级预警，构建闭环透明化运营体系',
      ],
      image: '/images/hm2-slide-1.jpg',
      imageAlt: '全链路物联与业务流转全程可视化架构图',
    },
    listMode: 'bullets',
    splits: [
      {
        title: '多源物联感知与设备统一接入',
        lines: [
          '统一接入工业边缘网关、智能电表、车载定位终端、便携追踪器与环境传感器等多类型硬件',
          '支持边缘侧数据滤波、断点续传与多协议自动转换，在复杂工业与弱网场景下依然稳定可靠',
          '提供在线设备台账与健康度自检看板，实时监控终端在线率、电量与数据上报频率',
        ],
        image: '/images/device.jpg',
        imageAlt: '多源物联感知与设备统一接入',
        bg: 'white',
        imageSide: 'right',
      },
      {
        title: '作业与提送状态实时可知',
        lines: [
          '从生产下线、备货集结、月台装卸到提送交接，关键现场节点状态自动触发更新',
          '结合园区电子围栏与移动扫码签到，精准采集到场、入位、完工与离场时间戳',
          '上下游协作团队共享实时作业动态，提前协同安排场地、设备与人员衔接，减少排队空等',
        ],
        image: '/images/factory.jpg',
        imageAlt: '作业与提送状态实时可知',
        bg: 'gray',
        imageSide: 'left',
      },
      {
        title: '全链路在途可视化跟踪',
        lines: [
          '融合多模卫星定位与基站辅助感知，实时呈现在途轨迹、行驶速度、剩余里程与预计到达时间',
          '支持任意时段历史轨迹完整回放与停留点明细分析，让每一次跨区调拨与干线运输清晰还原',
          '全景数字作战大屏一图统览全局在途运力与重点订单态势，辅助调度中心高效指挥',
        ],
        image: '/images/hm2-slide-2.png',
        imageAlt: '全链路在途可视化跟踪',
        bg: 'white',
        imageSide: 'right',
      },
      {
        title: '风险异常智能预警干预',
        lines: [
          '内置灵活可配的风控规则引擎，自动识别发运延迟、路线偏离、超时滞留及设备离线等异常工况',
          '预警通知秒级触达运营工作台与移动端责任人，跟踪记录干预措施与闭环时效，防患于未然',
        ],
        image: '/images/electronics.jpg',
        imageAlt: '风险异常智能预警干预',
        bg: 'gray',
        imageSide: 'left',
      },
      {
        title: '全节点履约时效监管',
        lines: [
          '围绕计划下达、准点发运、干线运行与按期交付设定 SLA 基准，全自动统计各阶段履约达成率',
          '精准识别全链路耗时瓶颈与高频延误节点，以真实时效数据驱动流程优化与服务升级',
        ],
        image: '/images/dashboard.jpg',
        imageAlt: '全节点履约时效监管',
        bg: 'white',
        imageSide: 'right',
      },
      {
        title: '微环境温湿度实时监控',
        lines: [
          '面向冷链医药、精密电子与化工品等高敏场景，连续采集仓储与车厢内温湿度、光照及震动指标',
          '指标临近安全阈值即刻触发声光与云端联动告警，指导现场人员及时处置，守护货品品质安全',
          '随单自动输出全程连续环境监测曲线报告，满足高标准质量合规审计与客户交付核验要求',
        ],
        image: '/images/water.jpg',
        imageAlt: '微环境温湿度实时监控',
        bg: 'gray',
        imageSide: 'left',
      },
      {
        title: '端到端数据链路全程不断链',
        lines: [
          '有机结合固定工业网关、车载物联网终端与轻量化移动应用，全面覆盖自有与外协作业场景',
          '从源头产线出库、多级中转分拨到终端签收闭环，多段数据自动关联贯通，确保全程信息零断层',
        ],
        image: '/images/chemical.jpg',
        imageAlt: '端到端数据链路全程不断链',
        bg: 'white',
        imageSide: 'right',
      },
    ],
  },

  digitization: {
    slug: 'digitization',
    pageTitle: '企业级数智化经营底座',
    seoDescription:
      '企业级数智化经营底座，汇聚一线设备运行、能耗监测与供应链履约全量数据，以 AI 智能预警与多维指标分析赋能管理层科学决策。',
    heroStyle: 'digitization',
    hero: {
      title: '企业级数智化经营底座',
      subtitle: '数据赋能，为企业设备运维与经营管理嵌入 AI 大脑',
      ctaText: '获取方案',
      ctaMarginTop: 100,
      image: '/images/hm2-slide-3.jpg',
      imageAlt: '企业级数智化经营底座数据驾驶舱',
    },
    cardGrid: {
      variant: '3-flat',
      items: [
        {
          icon: 'data-trust',
          title: '数据真实可靠',
          description: '基于一线设备与业务场景实时采集，真实可信',
        },
        {
          icon: 'cost-save',
          title: '节省管理成本',
          description: '数据采集核算自动化，减少人工统计与重复投入',
        },
        {
          icon: 'biz-value',
          title: '更具商业价值',
          description: '沉淀可复用数字资产，辅助经营策略精准升级',
        },
      ],
    },
    listMode: 'paragraphs',
    splits: [
      {
        title: '设备运行与能耗全渠道监测',
        lines: [
          '打通生产车间、仓储物流园区与公辅动力设施数据采集链路，实时汇聚关键设备开机率、运行负荷、综合效率及水电气热消耗指标，构建全局透明的数字监测底座。',
          '自动识别设备待机空转、异常高耗能时段与管网跑冒滴漏问题，生成分项能效诊断报告，助力企业推进预防性设备维护与精益节能降碳。',
        ],
        image: '/images/factory.jpg',
        imageAlt: '设备运行与能耗全渠道监测',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: 'AI 智能预判 异常数据实时预警',
        lines: [
          '融合多维时序数据分析与行业机理算法模型，对设备温升振动异常、能耗突增、库存水位失衡以及订单履约延误风险进行动态监测与超前预判。',
          '推动企业运营从“事后补救”向“事前预防”升级，系统在指标越限前主动推送分级告警与处置建议，显著降低非计划停机与履约违约风险。',
        ],
        image: '/images/data.jpg',
        imageAlt: 'AI 智能预判与异常数据实时预警',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '洞察真实经营状况 辅助决策升级',
        lines: [
          '贯通一线执行数据与管理会计口径，一屏统览订单履约率、单位产出能耗、设备稼动率、库存周转天数及项目毛利贡献等核心经营健康度指标。',
          '支持从集团全局经营驾驶舱逐级下钻至分子公司、业务事业部、单一产线或具体订单明细，以实时精准的数据洞察支撑战略规划与日常经营决策。',
        ],
        image: '/images/dashboard.jpg',
        imageAlt: '洞察真实经营状况辅助决策升级',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '多维指标核算 优选协作资源',
        lines: [
          '围绕准时交付率、响应速度、异常损耗率、服务合规度及综合成本等关键维度，自动构建供应商与承运服务商的动态数字化评估画像。',
          '按月度、季度自动输出多维绩效排名与同业对标分析报告，彻底告别主观印象评分与人工汇总偏差。',
          '帮助企业科学甄别高价值生态合作伙伴，持续优化外部资源池结构与年度寻源招标策略。',
        ],
        image: '/images/hm2-slide-3.jpg',
        imageAlt: '多维指标核算优选协作资源',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '赋能企业运营与供应链精细化分析',
        lines: [
          '将分散于物联网终端、业务执行系统与财务核算模块的海量历史记录进行标准化清洗治理，沉淀为高价值、可复用的企业级数智化数据资产底座。',
          '深度挖掘需求波动周期、产能瓶颈分布与全链路履约成本结构，持续输出可量化的精益改善洞察，构筑企业长期数字化核心竞争力。',
        ],
        image: '/images/hero.jpg',
        imageAlt: '赋能企业运营与供应链精细化分析',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
  },

  'top-design': {
    slug: 'top-design',
    pageTitle: '顶层方案设计',
    seoDescription:
      '聚焦企业数字化转型全局，提供从产业调研诊断、数字蓝图规划、业务流程重构到系统架构设计与分阶段落地路线图的全栈顶层方案设计服务。',
    heroStyle: 'paperless',
    hero: {
      title: '顶层方案设计 全域数字蓝图',
      badges: [
        { icon: 'smart', label: '前瞻规划' },
        { icon: 'synergy', label: '全局协同' },
        { icon: 'efficient', label: '精准高效' },
        { icon: 'safety', label: '架构稳健' },
        { icon: 'deploy', label: '可落地' },
      ],
      ctaText: '立即体验',
      ctaMarginTop: 100,
      image: '/images/hm2-slide-1.jpg',
      imageAlt: '数字供应链顶层方案设计蓝图',
    },
    cardGrid: {
      variant: '4-pain',
      heading: '传统数字化建设的痛点',
      items: [
        {
          icon: 'pain-dispatch',
          title: '规划割裂',
          bullets: [
            '各业务部门按局部需求单独采购系统，缺乏统一顶层视角',
            'ERP、MES、WMS 与物联终端长期各自为政，协同链路断裂',
          ],
        },
        {
          icon: 'pain-cost',
          title: '重复建设',
          bullets: [
            '技术栈与数据标准不统一，新旧系统叠加导致维护成本攀升',
            '接口改造成本高企，投入产出比难以量化评估',
          ],
        },
        {
          icon: 'pain-lag',
          title: '数据孤岛',
          bullets: [
            '主数据与编码规范缺失，跨环节信息口径不一致',
            '管理层无法实时穿透一线运行实况，决策响应明显滞后',
          ],
        },
        {
          icon: 'pain-control',
          title: '落地脱节',
          bullets: [
            '通用套装软件难以贴合行业特殊工艺与供应链流转逻辑',
            '缺少清晰分阶段实施路径，上线周期长且一线接受度低',
          ],
        },
      ],
    },
    listMode: 'bullets',
    splits: [
      {
        title: '深入产业调研 精准诊断业务堵点',
        lines: [
          '顾问与架构师团队深入园区、产线及供应链协作现场，梳理人、机、料、法、环与单证流转全要素',
          '量化识别跨部门协同断点、能耗浪费环节与信息延迟节点，形成清晰的现状诊断基线报告',
        ],
        image: '/images/dashboard.jpg',
        imageAlt: '深入产业调研精准诊断业务堵点',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '制定全链路数字供应链总体蓝图',
        lines: [
          '围绕企业中长期战略目标，构建“物联感知层—数据中枢层—业务协同层—智能决策层”四层演进蓝图',
          '统一基础主数据规范、设备编码标准与业务协同口径，确保后续各期建设无缝衔接',
        ],
        image: '/images/factory.jpg',
        imageAlt: '制定全链路数字供应链总体蓝图',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '业务流程标准化与跨端协同重构',
        lines: [
          '以端到端价值流为核心重塑计划排产、采购协同、仓储履约与在途交付标准作业流程',
          '剔除冗余手工审批与重复台账环节，打通核心企业与上下游供应商、承运方的数据流转通道',
        ],
        image: '/images/data.jpg',
        imageAlt: '业务流程标准化与跨端协同重构',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '高可扩展云边协同与接口架构设计',
        lines: [
          '规划高可用微服务与边缘计算协同架构，兼顾海量终端高并发采集与多云混合部署灵活性',
          '设计标准化 API 网关与事件驱动集成规范，平滑兼容企业既有 ERP、WMS、财务及老旧设备资产',
          '内置等保级安全隔离、权限矩阵与容灾备份方案，保障核心数字底座长期稳定演进',
        ],
        image: '/images/hm2-slide-1.jpg',
        imageAlt: '高可扩展云边协同与接口架构设计',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '分阶段实施路线图与 ROI 量化评估',
        lines: [
          '秉持“整体规划、急用先行、小步快跑”原则，优先选取高价值易见效场景切入试点验证',
          '为每个建设阶段明确里程碑交付物、资源配比与可量化的降本增效 KPI，保障投入产出清晰可控',
        ],
        image: '/images/hero.jpg',
        imageAlt: '分阶段实施路线图与量化评估',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
    valueGrid5: {
      heading: '顶层方案设计的应用价值',
      items: [
        {
          icon: 'val-cost',
          title: '避免盲目投入',
          lines: ['统一步调避免重复采购', 'IT 建设综合成本更可控'],
        },
        {
          icon: 'val-safe',
          title: '架构平滑演进',
          lines: ['兼顾当前痛点与长远拓展', '彻底保护既有信息化投资'],
        },
        {
          icon: 'val-cycle',
          title: '缩短交付周期',
          lines: ['路线图清晰权责明确', '重点项目加速试点上线'],
        },
        {
          icon: 'val-search',
          title: '统一数据口径',
          lines: ['打通跨系统主数据标准', '管理指标全域同源可查'],
        },
        {
          icon: 'val-open',
          title: '贴合产业实情',
          lines: ['拒绝脱离现场的空泛方案', '兼具专业度与可操作性'],
        },
      ],
    },
    advantagesList: {
      heading: '鑫链顶层规划的核心优势',
      items: [
        {
          icon: 'adv-team',
          title: '深耕产业物联网与供应链的专家团队',
          description:
            '核心架构师兼备企业数字化管理咨询与大型物联工程实践经验，能够精准把脉制造、园区与物流场景的真实痛点。',
        },
        {
          icon: 'adv-evidence',
          title: '成熟可复用的行业架构方法论沉淀',
          description:
            '沉淀覆盖设备物联接入、能耗双碳管控、订单全链协同与数据驾驶舱的标准化参考架构库，显著缩短规划周期。',
        },
        {
          icon: 'adv-security',
          title: '兼顾安全合规与信创适配的架构设计',
          description:
            '从顶层设计阶段即纳入数据分级加密、多租户隔离与自主可控部署标准，满足大型集团及重点园区安全合规审计要求。',
        },
        {
          icon: 'adv-legal',
          title: '从蓝图设计到落地交付的闭环负责制',
          description:
            '设计团队与实施交付团队同源协作，拒绝“纸上谈兵”式方案报告，确保每一项规划设计都能高保真转化为上线系统。',
        },
      ],
    },
  },

  'iot-sensing': {
    slug: 'iot-sensing',
    pageTitle: '多源物联感知',
    seoDescription:
      '基于全协议工业边缘网关与多源传感接入能力，实现跨厂商设备即插即用、毫秒级采集、断网续传与远程 OTA 运维，构建统一感知底座。',
    heroStyle: 'paperless',
    hero: {
      title: '多源物联感知 设备全量连接',
      badges: [
        { icon: 'smart', label: '全协议兼容' },
        { icon: 'efficient', label: '毫秒级采集' },
        { icon: 'dependable', label: '断网续传' },
        { icon: 'safety', label: '加密传输' },
        { icon: 'deploy', label: '即插即用' },
      ],
      ctaText: '立即体验',
      ctaMarginTop: 100,
      image: '/images/device.jpg',
      imageAlt: '多源物联感知与工业边缘网关',
    },
    cardGrid: {
      variant: '4-pain',
      heading: '传统设备联网与感知之痛',
      items: [
        {
          icon: 'pain-sensor',
          title: '协议繁杂',
          bullets: [
            '车间设备、智能仪表与车载终端品牌众多、接口协议互不兼容',
            '新设备接入常需定制开发驱动，联调周期长且维护难度高',
          ],
        },
        {
          icon: 'pain-lag',
          title: '数据易丢',
          bullets: [
            '厂区或移动在途网络信号波动频繁，极易出现采集断点与数据丢失',
            '高并发传感上报时缺少边缘滤波聚合，云端带宽与存储压力大',
          ],
        },
        {
          icon: 'pain-control',
          title: '响应滞后',
          bullets: [
            '故障告警完全依赖事后人工巡检发现，异常工况无法本地秒级联动',
            '边缘侧缺少轻量计算规则，关键风险控制过分依赖云端往返',
          ],
        },
        {
          icon: 'pain-cost',
          title: '运维成本高',
          bullets: [
            '分散在各厂区、车辆上的成百上千台网关终端在线状态难以统一掌握',
            '参数修改与固件升级需要工程师逐台赴现场插线调试',
          ],
        },
      ],
    },
    listMode: 'bullets',
    splits: [
      {
        title: '全协议工业网关 多源终端统一接入',
        lines: [
          '原生内置 Modbus、OPC UA、MQTT、BACnet、CAN 及 JT/T 808 等主流工业与车载协议解析引擎',
          '支持 PLC、CNC 机床、智能电表、温湿度传感器及定位终端免编程快速配置接入，显著压缩接入周期',
        ],
        image: '/images/device.jpg',
        imageAlt: '全协议工业网关多源终端统一接入',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '边缘智能计算 本地清洗聚合降噪',
        lines: [
          '在边缘网关侧实时完成高频数据采集、阈值滤波、特征提取与公式换算，剔除无效冗余报文',
          '支持在边缘本地直接配置越限告警与联动控制规则，即使弱网或断网状态下依然保持秒级本地自治',
        ],
        image: '/images/factory.jpg',
        imageAlt: '边缘智能计算本地清洗聚合降噪',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '毫秒级缓存与断网自动断点续传',
        lines: [
          '配备工业级大容量掉电保护缓存队列，在网络中断期间自动完整留存高精度时序传感记录',
          '链路恢复瞬间按时间顺序平稳批量补传上云，保证监控曲线与计量账单零缺口、连续可信',
        ],
        image: '/images/electronics.jpg',
        imageAlt: '毫秒级缓存与断网自动断点续传',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '标准化物模型沉淀 消除设备差异',
        lines: [
          '将不同厂商、不同型号物理设备的异构寄存器点位抽象映射为统一的资产属性、事件与服务模型',
          '上层能耗监测、健康预测与调度系统无需关心底层硬件差异，直接调用统一物模型数据接口',
          '新增同类设备或更换备件时直接复用既有物模型模板，真正实现一次建模、全域复用',
        ],
        image: '/images/water.jpg',
        imageAlt: '标准化物模型沉淀消除设备差异',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '大规模设备在线运维与 OTA 远程升级',
        lines: [
          '一屏统览全国各园区、产线网关在线状态、信号强度、CPU 负载与采集延迟健康指标',
          '支持跨区域批量远程下发点表配置、日志抓取诊断与断点续传固件 OTA 升级，免去现场奔波',
        ],
        image: '/images/data.jpg',
        imageAlt: '大规模设备在线运维与OTA远程升级',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
    valueGrid5: {
      heading: '多源物联感知的应用价值',
      items: [
        {
          icon: 'val-open',
          title: '设备即插即用',
          lines: ['内置丰富工业协议库', '新终端上线周期倍减'],
        },
        {
          icon: 'val-safe',
          title: '数据连续可信',
          lines: ['边缘缓存防断网丢失', '双向加密防数据篡改'],
        },
        {
          icon: 'val-cost',
          title: '降低运维开销',
          lines: ['云端集中诊断与 OTA', '减少现场工程师出差'],
        },
        {
          icon: 'val-cycle',
          title: '秒级异常感知',
          lines: ['毫秒级高频采集监控', '现场风险就地实时干预'],
        },
        {
          icon: 'val-search',
          title: '支撑上层智能',
          lines: ['统一标准化物模型输出', '赋能 AI 分析与业务协同'],
        },
      ],
    },
    advantagesList: {
      heading: '鑫链物联感知底座的核心优势',
      items: [
        {
          icon: 'adv-evidence',
          title: '软硬一体工业级边缘网关与驱动生态',
          description:
            '自研工业边缘采集引擎配合高防护硬件网关，历经高温、高湿与强电磁干扰复杂工业现场长期连续运行验证。',
        },
        {
          icon: 'adv-security',
          title: '端边云全链路安全认证与加密传输',
          description:
            '支持一机一密双向身份鉴权、TLS 国密通道传输与工业防火墙隔离，严防非法终端接入与敏感工况数据泄露。',
        },
        {
          icon: 'adv-legal',
          title: '千万级并发连接与高吞吐时序底座',
          description:
            '采用分布式消息路由与高压缩工业时序存储引擎，轻松承载大规模高频测点同时并发写入与亚秒级历史轨迹查询。',
        },
        {
          icon: 'adv-team',
          title: '开放式 SDK 与主流系统标准化对接',
          description:
            '向上层提供统一 MQTT、REST API 及规则引擎数据订阅转发能力，无缝喂数给企业 MES、EMS 及数字孪生应用。',
        },
      ],
    },
  },

  'in-transit-tracking': {
    slug: 'in-transit-tracking',
    pageTitle: '在途可视化跟踪',
    seoDescription:
      '融合北斗/GPS 定位、电子围栏与车载微环境传感监测，实现干线运输与多式联运在途轨迹可视、异常预警、时效管控与交付透明化。',
    heroStyle: 'paperless',
    hero: {
      title: '全链路在途可视化跟踪服务',
      badges: [
        { icon: 'smart', label: '精准定位' },
        { icon: 'efficient', label: '实时可视' },
        { icon: 'safety', label: '风险预警' },
        { icon: 'synergy', label: '多方协同' },
        { icon: 'deploy', label: '全网覆盖' },
      ],
      ctaText: '立即体验',
      ctaMarginTop: 100,
      image: '/images/hm2-slide-2.png',
      imageAlt: '全链路在途可视化跟踪监控大屏',
    },
    cardGrid: {
      variant: '4-pain',
      heading: '传统在途货物跟踪之痛',
      items: [
        {
          icon: 'pain-lag',
          title: '在途黑盒',
          bullets: [
            '货物离厂离库后即脱离企业监管视线，位置全靠电话层层追问',
            '外协车队与转包车辆轨迹分散在不同平台，难以一图统览全局',
          ],
        },
        {
          icon: 'pain-control',
          title: '异常滞后',
          bullets: [
            '车辆偏航、超时停靠或堵车延误往往在临近交付时才被察觉',
            '缺少主动分级告警机制，收货方与客户投诉频发、履约口碑受损',
          ],
        },
        {
          icon: 'pain-sensor',
          title: '品质失控',
          bullets: [
            '冷链、精密设备及危化品运输过程中的温湿度、震动状态难以实时掌握',
            '出现货损或断链时无法定位具体发生时间段与责任节点',
          ],
        },
        {
          icon: 'pain-dispatch',
          title: '协同断层',
          bullets: [
            '在途到达时间无法精准预估，月台与装卸班组常陷入盲等或集中拥堵',
            '发运方、承运方与收货客户无法基于同一套事实同步在途动态',
          ],
        },
      ],
    },
    listMode: 'bullets',
    splits: [
      {
        title: '全国干线轨迹一屏全景实时可视',
        lines: [
          '融合车载北斗/GPS 定位、便携式智能电子封锁与司机端小程序轨迹数据，实现车辆与货物同步追踪',
          '动态展示每票运单从提货出发、中途节点到抵达签收的全程轨迹回放与当前真实行驶状态',
        ],
        image: '/images/hm2-slide-2.png',
        imageAlt: '全国干线轨迹一屏全景实时可视',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '智能电子围栏与关键节点自动触发',
        lines: [
          '围绕始发园区、中转站台、重点高速服务区及收货门店灵活划定多边形电子围栏',
          '车辆驶入、停靠与驶离围栏自动完成到离报备与在途状态流转，彻底替代司机手工打卡汇报',
        ],
        image: '/images/dashboard.jpg',
        imageAlt: '智能电子围栏与关键节点自动触发',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '超时滞留与路线偏离主动实时预警',
        lines: [
          '基于历史路线库与动态路况精准预测预计到达时间（ETA），提前预判潜在晚点风险并通知收货端',
          '一旦检测到异常超长停留、偏离规定路线或疲劳驾驶风险，系统秒级向调度中心推送分级告警',
        ],
        image: '/images/electronics.jpg',
        imageAlt: '超时滞留与路线偏离主动实时预警',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '冷链微环境温湿度全程连续监管',
        lines: [
          '通过在途无线温湿度、门磁与倾角传感终端，毫秒级连续回传车厢内部环境参数曲线',
          '针对冷机故障导致的超温断链、非授权异常开门实时声光及弹窗告警，守护生鲜医药货品安全',
          '自动输出关联运单的全程环境合规报告，满足行业审计与收货方入库查验要求',
        ],
        image: '/images/water.jpg',
        imageAlt: '冷链微环境温湿度全程连续监管',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '上下游在线透明协同与客户自助查单',
        lines: [
          '自动生成带权限控管的在途跟踪分享链接，货主、收货客户与客服团队无需拨打电话即可扫码看位置',
          '联动目的园区提前 2 小时预告到车信息与装卸月台排期，显著提升收发两端整体流转效率',
        ],
        image: '/images/chemical.jpg',
        imageAlt: '上下游在线透明协同与客户自助查单',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
    valueGrid5: {
      heading: '在途可视化跟踪的应用价值',
      items: [
        {
          icon: 'val-search',
          title: '查货零人工询问',
          lines: ['在途位置全员在线透明', '减少 80% 电话跟催沟通'],
        },
        {
          icon: 'val-cycle',
          title: '准时交付率提升',
          lines: ['在途延误提前预警干预', 'ETA 到车预报精准调度'],
        },
        {
          icon: 'val-safe',
          title: '货损风险大幅降低',
          lines: ['温湿度与开关门全程监控', '异常责任节点清晰可溯'],
        },
        {
          icon: 'val-cost',
          title: '承运管控更科学',
          lines: ['基于客观轨迹沉淀绩效', '驱动服务商质量持续优化'],
        },
        {
          icon: 'val-open',
          title: '多式联运全兼容',
          lines: ['公路铁路海运一单贯通', '跨段轨迹接续完整不中断'],
        },
      ],
    },
    advantagesList: {
      heading: '鑫链在途可视化跟踪的核心优势',
      items: [
        {
          icon: 'adv-evidence',
          title: '多源定位融合与弱网抗丢包轨迹还原',
          description:
            '智能融合北斗、基站与路网纠偏算法，即使经过隧道、山区与跨省盲区依然自动平滑补全高精准完整轨迹。',
        },
        {
          icon: 'adv-legal',
          title: '软硬件协同的轻量级免安装接入方案',
          description:
            '既支持对接车辆前装车机与企业自有 GPS，也可配合便携循环使用的超长续航物联网传感器即贴即用。',
        },
        {
          icon: 'adv-security',
          title: '按运单授权的细粒度隐私与安全管控',
          description:
            '严格遵循运单生命周期自动开启与关闭外链轨迹分享权限，保护车辆与商业线路敏感信息不外泄。',
        },
        {
          icon: 'adv-team',
          title: '与异常处置和结算系统闭环联动',
          description:
            '在途轨迹、围栏到达时间与温湿度曲线自动作为电子回单附属证据链，直接支撑赔付定责与时效考核结算。',
        },
      ],
    },
  },

  'energy-monitoring': {
    slug: 'energy-monitoring',
    pageTitle: '设备运行与能耗监测',
    seoDescription:
      '构建工业设备健康基线模型与多维分项能耗计量体系，实现故障劣化提前预警、空载异常定位与碳排统计分析，助力企业持续降本降碳。',
    heroStyle: 'paperless',
    hero: {
      title: '设备运行健康与能耗精细监测',
      badges: [
        { icon: 'smart', label: '机理预警' },
        { icon: 'eco', label: '节能降碳' },
        { icon: 'efficient', label: '分项计量' },
        { icon: 'dependable', label: '降停机' },
        { icon: 'safety', label: '安全运维' },
      ],
      ctaText: '立即体验',
      ctaMarginTop: 100,
      image: '/images/factory.jpg',
      imageAlt: '设备运行健康监测与能效管理中心',
    },
    cardGrid: {
      variant: '4-pain',
      heading: '传统设备运维与能耗管理之痛',
      items: [
        {
          icon: 'pain-control',
          title: '停机损失大',
          bullets: [
            '核心机台依赖“事后抢修”或“固定周期盲目保养”，突发停机代价高昂',
            '轴承磨损、温升偏高等早期轻微劣化难以靠人工耳听眼看发现',
          ],
        },
        {
          icon: 'pain-cost',
          title: '用能一笔糊涂账',
          bullets: [
            '厂区仅靠月底总表核算电费水费，说不清电究竟耗在哪条产线、哪道工序',
            '待机空转、“跑冒滴漏”与峰值异常用电常年存在却无从定位',
          ],
        },
        {
          icon: 'pain-lag',
          title: '巡检低效失真',
          bullets: [
            '依赖抄表员每日手写记录电流温度，费时费力且容易漏记错录',
            '设备异常瞬间波动往往发生在巡检间隔期内，事后难以复盘原因',
          ],
        },
        {
          icon: 'pain-kpi',
          title: '双碳核算难',
          bullets: [
            '缺少按单品产值统计的实时碳排与单耗台账，无法满足绿色供应链审计',
            '节能技改前后效果缺少连续客观测算对比，难以评估真实回报',
          ],
        },
      ],
    },
    listMode: 'bullets',
    splits: [
      {
        title: '振动与温升双基线 提前预警设备劣化',
        lines: [
          '实时采集关键电机、空压机、泵组及加工中心的高频振动频谱、轴承温度与三相电流波形',
          '结合时序机理模型为每台关键设备建立动态健康基线，在故障演变为非计划停机前数天发出预警',
        ],
        image: '/images/factory.jpg',
        imageAlt: '振动与温升双基线提前预警设备劣化',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '厂区车间产线多维分项能源精细计量',
        lines: [
          '构建覆盖全厂水、电、气、冷、热的四级能源计量树，精确到单台高耗能设备与单班次生产任务',
          '实时呈现分项用能占比、负荷峰谷分布与功率因数走势，让每一度电的去向清晰可见、可核算',
        ],
        image: '/images/device.jpg',
        imageAlt: '厂区车间产线多维分项能源精细计量',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '待机空转与跑冒滴漏用能异常秒级定位',
        lines: [
          '自动比对设备停机计划与实时功率曲线，精准揪出非生产时段忘关机、空载高耗电及管网泄漏点',
          '针对超容需量、功率因数过低与突发能耗激增及时推送排查工单，立竿见影压降基本电费浪费',
        ],
        image: '/images/water.jpg',
        imageAlt: '待机空转与跑冒滴漏用能异常秒级定位',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '结合产量的单耗核算与峰谷排产优化',
        lines: [
          '把 MES 完工产量数据与对应时间窗能耗自动关联，算出各产品单件电耗、单吨蒸汽消耗等精准指标',
          '识别不同班组、同型机台的能效标杆差距，引导高耗能工序避峰就谷运行以享受谷时电价红利',
          '在开展变频改造或工艺优化后提供严谨的同环比基准验证报告，让每一笔节能成效可计量',
        ],
        image: '/images/chemical.jpg',
        imageAlt: '结合产量的单耗核算与峰谷排产优化',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '自动化能效看板与碳排统计报表沉淀',
        lines: [
          '一键自动生成日、月、年度能源消耗与碳排放核算报表，彻底释放人工抄表汇总工作量',
          '支持多厂区能效横向对标与碳足迹数据追溯导出，轻松应对下游大客户绿色审计与 ESG 披露要求',
        ],
        image: '/images/dashboard.jpg',
        imageAlt: '自动化能效看板与碳排统计报表沉淀',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
    valueGrid5: {
      heading: '设备健康与能耗监测的应用价值',
      items: [
        {
          icon: 'val-safe',
          title: '非计划停机下降',
          lines: ['故障早期劣化提前预警', '关键产线连续稳定运行'],
        },
        {
          icon: 'val-cost',
          title: '单位产值电耗降低',
          lines: ['揪出空载与跑冒滴漏', '综合用能成本持续压降'],
        },
        {
          icon: 'val-cycle',
          title: '运维走向预测性',
          lines: ['告别盲目定期换件保养', '备品备件与工时更精准'],
        },
        {
          icon: 'val-search',
          title: '碳排账本一目了然',
          lines: ['精准分项核算自动出表', '轻松响应绿色合规要求'],
        },
        {
          icon: 'val-open',
          title: '老旧设备无缝改造',
          lines: ['外挂传感采集免拆停机', '快速赋能存量工业资产'],
        },
      ],
    },
    advantagesList: {
      heading: '鑫链健康与能效平台的核心优势',
      items: [
        {
          icon: 'adv-evidence',
          title: '机理模型与 AI 时序算法双轮驱动',
          description:
            '不仅依赖通用异常检测，更针对风机、泵组、压缩机及精密加工设备沉淀了行业特征频谱与健康评分模型。',
        },
        {
          icon: 'adv-legal',
          title: '预警—派单—维保—复盘全闭环处置',
          description:
            '设备劣化告警或能耗越限后自动触发点检维保工单并追踪整改结果，确保问题真正闭环消除而非石沉大海。',
        },
        {
          icon: 'adv-security',
          title: '全自动计量采集与防篡改审计账本',
          description:
            '直接对接智能计量表计并保留完整时序采集流水，让节能核算与碳排数据真实客观、经得起第三方核查。',
        },
        {
          icon: 'adv-team',
          title: '低成本微侵入式传感改造快速见效',
          description:
            '支持无线磁吸测振测温终端与开口式互感器部署，不停产即可在数小时内完成单条产线监测上线。',
        },
      ],
    },
  },

  'data-decision': {
    slug: 'data-decision',
    pageTitle: '经营数据化决策',
    seoDescription:
      '打破跨系统数据烟囱，融合全链路设备、履约与经营财务指标打造企业级数据化驾驶舱，实现一屏统览、AI 异常归因与精准经营决策升级。',
    heroStyle: 'paperless',
    hero: {
      title: '经营数据化决策 嵌入 AI 大脑',
      badges: [
        { icon: 'smart', label: 'AI 洞察' },
        { icon: 'integration', label: '全域融合' },
        { icon: 'efficient', label: '实时看板' },
        { icon: 'dependable', label: '精准归因' },
        { icon: 'synergy', label: '辅助决策' },
      ],
      ctaText: '立即体验',
      ctaMarginTop: 100,
      image: '/images/hm2-slide-3.jpg',
      imageAlt: '企业经营数据化决策与AI驾驶舱',
    },
    cardGrid: {
      variant: '4-pain',
      heading: '传统企业经营决策之痛',
      items: [
        {
          icon: 'pain-lag',
          title: '报表滞后',
          bullets: [
            '各业务系统数据散落孤立，财务与运营人员每月耗费大量时间手工拼表',
            '管理层看到的往往是十几天前的滞后结果，错失最佳经营调整窗口',
          ],
        },
        {
          icon: 'pain-kpi',
          title: '口径混乱',
          bullets: [
            '生产、仓储、物流与财务部门对履约率、毛利及损耗的定义标准不一致',
            '经营复盘会上各执一词、互相扯皮，难以聚焦问题本质快速拍板',
          ],
        },
        {
          icon: 'pain-trace',
          title: '只知现象',
          bullets: [
            '传统静态报表只能展示“成本涨了、交期延了”的表面汇总数字',
            '缺少层层下钻与因果归因工具，找不到拉低利润的具体客户、线路或机台',
          ],
        },
        {
          icon: 'pain-cost',
          title: '经验盲区',
          bullets: [
            '备货计划、运力储备与供应商汰换过分依赖少数骨干的个人历史经验',
            '面对市场波动与突发供应链冲击时缺乏量化推演依据，决策风险高',
          ],
        },
      ],
    },
    listMode: 'bullets',
    splits: [
      {
        title: '全域数据自动汇聚 打造统一指标中枢',
        lines: [
          '自动抽取生产执行、物联网传感、供应链履约与业财结算数据，统一清洗对齐为标准化企业指标库',
          '为产能利用率、准时交付率、单位能耗成本与单票毛利确立全公司唯一可信口径，彻底告别手工做表',
        ],
        image: '/images/dashboard.jpg',
        imageAlt: '全域数据自动汇聚打造统一指标中枢',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '高管经营驾驶舱 一屏穿透全局实况',
        lines: [
          '面向董事长、运营总监与园区负责人打造分角色实时驾驶舱，关键营收、产能、安全与交付指标实时跳动',
          '支持从全国大区逐级下钻至单个工厂、产线、车辆与具体订单，宏观统筹与微观细节无缝切换',
        ],
        image: '/images/data.jpg',
        imageAlt: '高管经营驾驶舱一屏穿透全局实况',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: 'AI 异动诊断 自动定位亏损与瓶颈根因',
        lines: [
          '7×24 小时自动扫描各业务条线核心 KPI 波动趋势，发现成本抬升或效率滑坡第一时间主动标红提示',
          '通过多维归因钻取直接锁定具体拖累盈利的亏损线路、低效承运方、高能耗工序或滞销库存品类',
        ],
        image: '/images/hm2-slide-3.jpg',
        imageAlt: 'AI异动诊断自动定位亏损与瓶颈根因',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '供应商与承运方多维绩效优选评估',
        lines: [
          '沉淀准时率、异常率、签收及时率、温控合规率与报价竞争力多维数据模型，客观刻画合作伙伴画像',
          '周期性自动输出优劣势排名报告与同业均值对标，为企业寻源招采、份额分配与末位淘汰提供刚性依据',
          '帮助企业持续优化外部生态合作伙伴结构，不断提升供应链整体韧性与成本竞争优势',
        ],
        image: '/images/electronics.jpg',
        imageAlt: '供应商与承运方多维绩效优选评估',
        bg: 'white',
        imageSide: 'left',
      },
      {
        title: '智能预测推演 赋能前瞻性经营战略决策',
        lines: [
          '基于多周期历史履约与季节性需求波动规律，智能预测未来 30–90 天订单峰值、产能缺口与资金占用',
          '辅助管理者在淡旺季切换、新园区布局或定价策略调整前开展量化模拟推演，推动决策从“事后复盘”升级为“事前预见”',
        ],
        image: '/images/hero.jpg',
        imageAlt: '智能预测推演赋能前瞻性经营战略决策',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
    valueGrid5: {
      heading: '经营数据化决策的应用价值',
      items: [
        {
          icon: 'val-cycle',
          title: '报表产出零延迟',
          lines: ['告别月底手工拼表', '经营实况秒级实时呈现'],
        },
        {
          icon: 'val-search',
          title: '跨部门同源同口径',
          lines: ['统一企业指标计算体系', '沟通对齐高效无争议'],
        },
        {
          icon: 'val-cost',
          title: '精准堵住利润流失',
          lines: ['自动定位低效亏损环节', '经营毛利结构持续优化'],
        },
        {
          icon: 'val-safe',
          title: '优选优质生态伙伴',
          lines: ['客观量化评价合作绩效', '增强供应链交付稳定性'],
        },
        {
          icon: 'val-open',
          title: '人人可用直观易懂',
          lines: ['可视化看板移动端同步', '一线到高管协同决策'],
        },
      ],
    },
    advantagesList: {
      heading: '鑫链经营决策驾驶舱的核心优势',
      items: [
        {
          icon: 'adv-evidence',
          title: '基于一线真实物联与业务全量事实底座',
          description:
            '指标均源自终端设备采集、现场执行与电子结算实时流水，避免脱离一线的“美化报表”，保障决策依据高度保真。',
        },
        {
          icon: 'adv-legal',
          title: '内置制造业与供应链精益运营指标模型库',
          description:
            '开箱即用数百项经过大型实体企业验证的设备、能耗、仓配与财务分析模型，上线即可获得专家级洞察视角。',
        },
        {
          icon: 'adv-security',
          title: '严密的行级数据权限隔离与移动安全访问',
          description:
            '依据组织层级与业务分工精细控制各岗位可见指标范围，同时支持 PC 决策大屏与高管移动端安全随时审阅。',
        },
        {
          icon: 'adv-team',
          title: '灵活可扩展的自定义看板与 AI 问数演进能力',
          description:
            '支持业务团队拖拽式按需扩展个性化分析主题，伴随企业数字化进程沉淀持续进化的经营智慧大脑。',
        },
      ],
    },
  },
}
