export interface ServicePageMeta {
  slug: string
  group: string
  title: string
  defaultHeroTitle: string
  defaultHeroSubtitle: string
  defaultCtaText: string
  defaultHeroImage: string
  defaultSeoDescription: string
  defaultSplits: Array<{
    title: string
    lines: string[]
    image: string
    bg: 'gray' | 'white'
    imageSide: 'left' | 'right'
  }>
}

export interface ServicePageDraft {
  pageTitle: string
  seoDescription: string
  hero: {
    title: string
    subtitle: string
    note: string
    ctaText: string
    image: string
    imageAlt: string
    badges: Array<{ icon: string; label: string }>
  }
  cardGrid: {
    heading: string
    items: Array<{
      icon: string
      title: string
      description: string
      bullets: string[]
    }>
  }
  overviewBanner?: {
    heading: string
    lines: string[]
    image: string
    imageAlt: string
  } | null
  splits: Array<{
    title: string
    lines: string[]
    image: string
    imageAlt: string
    bg: 'gray' | 'white'
    imageSide: 'left' | 'right'
  }>
  valueGrid5?: {
    heading: string
    items: Array<{ icon: string; title: string; lines: string[] }>
  } | null
  advantagesList?: {
    heading: string
    items: Array<{ icon: string; title: string; description: string }>
  } | null
}

export const SERVICE_PAGE_META: ServicePageMeta[] = [
  {
    slug: 'supply-chain',
    group: '打造数字供应链体系',
    title: '打造数字供应链体系',
    defaultHeroTitle: '打造数字供应链体系',
    defaultHeroSubtitle: '提升全链运作效率，打破企业与上下游协同壁垒',
    defaultCtaText: '立即体验',
    defaultHeroImage: '/images/dashboard.jpg',
    defaultSeoDescription: '打造数字供应链体系，提供从顶层方案设计到全栈数字化协同能力，打通全链路协同。',
    defaultSplits: [
      {
        title: '全流程覆盖 产业数智协同',
        lines: [
          '贯通采购寻源、生产计划、仓储调度、在途流转与终端交付全业务链条，消除跨部门信息壁垒',
          '连接核心企业、供应商、仓储中心与承运伙伴，构建多方实时在线、高效响应的数字协同网络',
        ],
        image: '/images/dashboard.jpg',
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '多源物联接入，设备即插即用',
        lines: [
          '标准化接入工业网关、PLC、智能电表、温湿度传感器及车载终端等多源异构硬件设备',
          '原生兼容主流工业与物联通信协议，大幅缩短现场联调上线周期',
        ],
        image: '/images/device.jpg',
        bg: 'white',
        imageSide: 'left',
      },
    ],
  },
  {
    slug: 'top-design',
    group: '打造数字供应链体系',
    title: '数字供应链顶层方案设计',
    defaultHeroTitle: '数字供应链顶层方案设计',
    defaultHeroSubtitle: '蓝图规划与体系设计，明确数字供应链演进路线',
    defaultCtaText: '预约架构咨询',
    defaultHeroImage: '/images/data.jpg',
    defaultSeoDescription: '提供数字供应链业务梳理、蓝图设计与分阶段演进路线规划服务。',
    defaultSplits: [
      {
        title: '业务诊断与目标指标拆解',
        lines: [
          '深入采购、仓储、干线、园区月台与财务对账现场，量化瓶颈成本与提效空间',
          '建立可落地的 KPI 指标树，确保数字化投入与经营收益同频共振',
        ],
        image: '/images/data.jpg',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
  },
  {
    slug: 'paperless',
    group: '打造数字供应链体系',
    title: '端到端无纸化落地实施',
    defaultHeroTitle: '端到端无纸化落地实施',
    defaultHeroSubtitle: '告别纸质单据流转，电子签收与合规存证全线上闭环',
    defaultCtaText: '立即体验',
    defaultHeroImage: '/images/factory.jpg',
    defaultSeoDescription: '实现发运单、出入园放行条、电子回单全流程无纸化流转与自动对账归档。',
    defaultSplits: [
      {
        title: '电子回单秒级签署与防篡改存证',
        lines: [
          '融合地理围栏校验、身份核验与时间戳存证，司机、收货方与货主实时确认签收状态',
          '回单异常照片与货差明细自动关联运单，财务结算对账效率成倍提升',
        ],
        image: '/images/factory.jpg',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
  },
  {
    slug: 'visual',
    group: '构建全链路可视化协同能力',
    title: '全链路可视化协同能力',
    defaultHeroTitle: '全链路可视化协同能力',
    defaultHeroSubtitle: '从工厂生产到终端交付，全要素实时在线可视',
    defaultCtaText: '立即体验',
    defaultHeroImage: '/images/dashboard.jpg',
    defaultSeoDescription: '打通厂内月台、在途轨迹、冷链温控与异常预警的全链路可视化协同服务。',
    defaultSplits: [
      {
        title: '多端实时状态协同，异常毫秒触达',
        lines: [
          '一屏汇总订单执行进度、车辆到达预计时间与各节点告警态势',
          '支持供应链控制塔联动业务处置闭环，从被动救火升级为主动风控',
        ],
        image: '/images/dashboard.jpg',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
  },
  {
    slug: 'iot-sensing',
    group: '构建全链路可视化协同能力',
    title: '物联网感知与设备健康监控',
    defaultHeroTitle: '物联网感知与设备健康监控',
    defaultHeroSubtitle: '广泛接入多源工业与车载传感器，状态全面感知',
    defaultCtaText: '申请硬件接入',
    defaultHeroImage: '/images/device.jpg',
    defaultSeoDescription: '工业网关、温湿度计、车载智能终端统一接入与设备健康度实时评估。',
    defaultSplits: [
      {
        title: '异构硬件统一接入与健康度画像',
        lines: [
          '统一管理产线传感器、储能装置与在途冷链探头，实时检测离线、漂移与故障前兆',
          '远程下发采集策略与固件升级任务，降低大规模物联网运维门槛',
        ],
        image: '/images/device.jpg',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
  },
  {
    slug: 'in-transit-tracking',
    group: '构建全链路可视化协同能力',
    title: '在途全程跟踪与异常预警',
    defaultHeroTitle: '在途全程跟踪与异常预警',
    defaultHeroSubtitle: '跨组织透明协同，让每一次干线与城配履约可控',
    defaultCtaText: '立即体验',
    defaultHeroImage: '/images/electronics.jpg',
    defaultSeoDescription: '融合北斗定位、电子围栏、温湿度越限与主动安全分析的全程在途跟踪服务。',
    defaultSplits: [
      {
        title: '超时滞留与温控断链秒级告警',
        lines: [
          '针对路线偏离、异常停留、门磁非法开启及冷链越限自动触发多级协同预警',
          '上下游货主与承运方按权限共享可控履约视图，增强交付确定性',
        ],
        image: '/images/electronics.jpg',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
  },
  {
    slug: 'digitization',
    group: '打造企业级数智化底座',
    title: '企业级数智化底座',
    defaultHeroTitle: '企业级数智化底座',
    defaultHeroSubtitle: '安全合规高可用架构，赋能全场景业务敏捷创新',
    defaultCtaText: '咨询底座架构',
    defaultHeroImage: '/images/data.jpg',
    defaultSeoDescription: '打造高可用、强安全的工业物联网时序数据底座与企业级数智协同中台。',
    defaultSplits: [
      {
        title: '多系统集成与统一业务数据资产',
        lines: [
          '无缝对接 ERP、WMS、MES 与财务结算系统，消除组织内外部数据孤岛',
          '沉淀标准化主数据与实时事件流，为 AI 调度与经营决策提供高质量数据基座',
        ],
        image: '/images/data.jpg',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
  },
  {
    slug: 'energy-monitoring',
    group: '打造企业级数智化底座',
    title: '工厂园区能耗监测与碳排管理',
    defaultHeroTitle: '工厂园区能耗监测与碳排管理',
    defaultHeroSubtitle: '精细计量水电气热与运输碳排，助力绿色低碳转型',
    defaultCtaText: '获取双碳方案',
    defaultHeroImage: '/images/chemical.jpg',
    defaultSeoDescription: '覆盖园区能效分析、异常空载告警与范围三物流碳排核算的绿色数字化管理服务。',
    defaultSplits: [
      {
        title: '分项用能诊断与范围三碳账本',
        lines: [
          '按产线与工序精准定位高耗能峰谷环节，输出可执行节能优化策略',
          '基于真实运单里程与载重实测数据构建可审计的供应链碳排放台账',
        ],
        image: '/images/chemical.jpg',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
  },
  {
    slug: 'data-decision',
    group: '打造企业级数智化底座',
    title: '智能数据分析与运营决策',
    defaultHeroTitle: '智能数据分析与运营决策',
    defaultHeroSubtitle: '海量业务数据沉淀为可量化、可落地的经营洞察',
    defaultCtaText: '预约演示',
    defaultHeroImage: '/images/water.jpg',
    defaultSeoDescription: '单车单趟核算、智能配载运筹优化与多维经营看板助力管理层科学决策。',
    defaultSplits: [
      {
        title: '单趟毛利核算与智能运筹优化',
        lines: [
          '自动归集油电、路桥、维保与营收数据，敏捷洞察每一条干线与车队的真实利润',
          '结合需求预测与运力池动态匹配，持续压缩空驶与库存周转成本',
        ],
        image: '/images/water.jpg',
        bg: 'gray',
        imageSide: 'right',
      },
    ],
  },
]

export function extractServiceSlug(path?: string): string {
  if (!path || !path.startsWith('/services/')) return ''
  const raw = path.slice('/services/'.length).split('?')[0]?.split('#')[0]?.trim().toLowerCase() || ''
  return /^[a-z0-9](?:[a-z0-9-]{0,48}[a-z0-9])?$/.test(raw) ? raw : ''
}

export function createDefaultServicePageDraft(slug: string, customTitle?: string): ServicePageDraft {
  const cleanTitle = customTitle?.trim() || ''
  const meta = SERVICE_PAGE_META.find((m) => m.slug === slug)
  if (meta) {
    const resolvedTitle = cleanTitle || meta.title
    return {
      pageTitle: resolvedTitle,
      seoDescription: meta.defaultSeoDescription,
      hero: {
        title: cleanTitle || meta.defaultHeroTitle,
        subtitle: meta.defaultHeroSubtitle,
        note: '支持按业务场景灵活组合与全栈部署',
        ctaText: meta.defaultCtaText,
        image: meta.defaultHeroImage,
        imageAlt: `${resolvedTitle}示意图`,
        badges: [
          { icon: 'smart', label: '智能' },
          { icon: 'synergy', label: '协同' },
          { icon: 'efficient', label: '高效' },
          { icon: 'integration', label: '一体化' },
        ],
      },
      cardGrid: {
        heading: '核心价值与场景痛点破解',
        items: [
          { icon: 'omni-channel', title: '全渠道协同', description: '打通上下游与多源物联网感知数据', bullets: [] },
          { icon: 'standard', title: '统一运作标准', description: '标准化流程沉淀，支持快速复制推广', bullets: [] },
          { icon: 'multi-scene', title: '多场景适用', description: '兼容仓储、干线、园区与能耗协同', bullets: [] },
          { icon: 'fast-deploy', title: '轻量化部署', description: '模块化按需启用，敏捷上线见效', bullets: [] },
        ],
      },
      overviewBanner: null,
      splits: meta.defaultSplits.map((s) => ({
        title: s.title,
        lines: [...s.lines],
        image: s.image,
        imageAlt: s.title,
        bg: s.bg,
        imageSide: s.imageSide,
      })),
      valueGrid5: null,
      advantagesList: null,
    }
  }

  const pageTitle = cleanTitle || '新数字供应链专题'
  return {
    pageTitle,
    seoDescription: `${pageTitle}专题介绍，覆盖业务协同、物联网接入与精细化运营能力。`,
    hero: {
      title: pageTitle,
      subtitle: '围绕真实业务流程提供模块化数字化支撑，实现多角色线上协同与过程透明可控',
      note: '支持按业务场景灵活组合与全栈部署',
      ctaText: '立即咨询',
      image: '',
      imageAlt: pageTitle,
      badges: [
        { icon: 'smart', label: '智能' },
        { icon: 'synergy', label: '协同' },
        { icon: 'efficient', label: '高效' },
        { icon: 'integration', label: '一体化' },
      ],
    },
    cardGrid: {
      heading: '核心能力与业务价值',
      items: [
        { icon: 'omni-channel', title: '多端协同接入', description: '支持客户端、工作台与现场移动终端统一接入', bullets: [] },
        { icon: 'standard', title: '标准流程管控', description: '关键业务节点线上留痕，减少人工传单误差', bullets: [] },
        { icon: 'multi-scene', title: '多场景灵活适配', description: '覆盖港口物流、园区仓储、制造产线与工业物联', bullets: [] },
        { icon: 'fast-deploy', title: '敏捷上线交付', description: '依托标准化组件快速配置实施与持续运维', bullets: [] },
      ],
    },
    overviewBanner: null,
    splits: [
      {
        title: `${pageTitle}核心业务架构`,
        lines: [
          '打通多部门作业单据与现场执行终端，保障关键流程信息实时回传',
          '结合异常预警与多维统计报表，为一线操作与管理决策提供准确依据',
        ],
        image: '',
        imageAlt: pageTitle,
        bg: 'gray',
        imageSide: 'right',
      },
      {
        title: '全流程数据沉淀与可追溯监管',
        lines: [
          '所有单据流水、设备监测参数与审批记录按规则统一归档，方便随时溯源核验',
          '支持通过标准接口对接企业既有 ERP、WMS 与财务对账体系',
        ],
        image: '',
        imageAlt: `${pageTitle}数据架构`,
        bg: 'white',
        imageSide: 'left',
      },
    ],
    valueGrid5: null,
    advantagesList: null,
  }
}

export function normalizeServicePageDraft(
  raw: any,
  slug: string,
  fallbackTitle?: string,
): ServicePageDraft {
  const def = createDefaultServicePageDraft(slug, fallbackTitle)
  const hero = raw?.hero ?? {}
  const cardGrid = raw?.cardGrid ?? {}
  const banner = raw?.overviewBanner
  const v5 = raw?.valueGrid5
  const adv = raw?.advantagesList

  return {
    pageTitle: typeof raw?.pageTitle === 'string' && raw.pageTitle.trim() ? raw.pageTitle : def.pageTitle,
    seoDescription: typeof raw?.seoDescription === 'string' ? raw.seoDescription : def.seoDescription,
    hero: {
      title: typeof hero.title === 'string' && hero.title.trim() ? hero.title : def.hero.title,
      subtitle: typeof hero.subtitle === 'string' ? hero.subtitle : def.hero.subtitle,
      note: typeof hero.note === 'string' ? hero.note : def.hero.note,
      ctaText: typeof hero.ctaText === 'string' && hero.ctaText.trim() ? hero.ctaText : def.hero.ctaText,
      image: typeof hero.image === 'string' ? hero.image : def.hero.image,
      imageAlt: typeof hero.imageAlt === 'string' ? hero.imageAlt : def.hero.imageAlt,
      badges: Array.isArray(hero.badges)
        ? hero.badges.map((b: any) => ({
            icon: String(b?.icon || 'smart'),
            label: String(b?.label || ''),
          }))
        : [...def.hero.badges],
    },
    cardGrid: {
      heading: typeof cardGrid.heading === 'string' ? cardGrid.heading : def.cardGrid.heading,
      items: Array.isArray(cardGrid.items)
        ? cardGrid.items.map((it: any) => ({
            icon: String(it?.icon || 'omni-channel'),
            title: String(it?.title || ''),
            description: String(it?.description || ''),
            bullets: Array.isArray(it?.bullets) ? it.bullets.map((x: any) => String(x)) : [],
          }))
        : def.cardGrid.items.map((x) => ({ ...x, bullets: [...x.bullets] })),
    },
    overviewBanner:
      banner && typeof banner === 'object'
        ? {
            heading: String(banner.heading || ''),
            lines: Array.isArray(banner.lines) ? banner.lines.map((x: any) => String(x)) : [],
            image: banner.image != null ? String(banner.image) : '',
            imageAlt: String(banner.imageAlt || ''),
          }
        : null,
    splits: Array.isArray(raw?.splits)
      ? raw.splits.map((sp: any) => ({
          title: String(sp?.title || ''),
          lines: Array.isArray(sp?.lines) ? sp.lines.map((x: any) => String(x)) : [],
          image: sp?.image != null ? String(sp.image) : '',
          imageAlt: String(sp?.imageAlt || ''),
          bg: sp?.bg === 'white' ? 'white' : 'gray',
          imageSide: sp?.imageSide === 'left' ? 'left' : 'right',
        }))
      : def.splits.map((s) => ({ ...s, lines: [...s.lines] })),
    valueGrid5:
      v5 && typeof v5 === 'object'
        ? {
            heading: String(v5.heading || ''),
            items: Array.isArray(v5.items)
              ? v5.items.map((it: any) => ({
                  icon: String(it?.icon || 'val-cost'),
                  title: String(it?.title || ''),
                  lines: Array.isArray(it?.lines) ? it.lines.map((x: any) => String(x)) : [],
                }))
              : [],
          }
        : null,
    advantagesList:
      adv && typeof adv === 'object'
        ? {
            heading: String(adv.heading || ''),
            items: Array.isArray(adv.items)
              ? adv.items.map((it: any) => ({
                  icon: String(it?.icon || 'adv-legal'),
                  title: String(it?.title || ''),
                  description: String(it?.description || ''),
                }))
              : [],
          }
        : null,
  }
}

export function serializeServicePageDraft(draft: ServicePageDraft): Record<string, any> {
  const out: Record<string, any> = {
    pageTitle: draft.pageTitle.trim(),
    seoDescription: draft.seoDescription.trim(),
    hero: {
      title: draft.hero.title.trim(),
      subtitle: draft.hero.subtitle.trim(),
      note: draft.hero.note.trim(),
      ctaText: draft.hero.ctaText.trim(),
      image: draft.hero.image.trim(),
      imageAlt: draft.hero.imageAlt.trim(),
      badges: draft.hero.badges
        .filter((b) => b.label.trim())
        .map((b) => ({ icon: b.icon.trim() || 'smart', label: b.label.trim() })),
    },
    cardGrid: {
      heading: draft.cardGrid.heading.trim(),
      items: draft.cardGrid.items
        .filter((it) => it.title.trim())
        .map((it) => ({
          icon: it.icon.trim() || 'omni-channel',
          title: it.title.trim(),
          description: it.description.trim(),
          bullets: it.bullets.map((x) => x.trim()).filter(Boolean),
        })),
    },
    splits: draft.splits
      .filter((sp) => sp.title.trim())
      .map((sp) => ({
        title: sp.title.trim(),
        lines: sp.lines.map((x) => x.trim()).filter(Boolean),
        image: sp.image.trim(),
        imageAlt: sp.imageAlt.trim(),
        bg: sp.bg === 'white' ? 'white' : 'gray',
        imageSide: sp.imageSide === 'left' ? 'left' : 'right',
      })),
  }
  if (draft.overviewBanner) {
    out.overviewBanner = {
      heading: draft.overviewBanner.heading.trim(),
      lines: draft.overviewBanner.lines.map((x) => x.trim()).filter(Boolean),
      image: draft.overviewBanner.image.trim(),
      imageAlt: draft.overviewBanner.imageAlt.trim(),
    }
  }
  if (draft.valueGrid5) {
    out.valueGrid5 = {
      heading: draft.valueGrid5.heading.trim(),
      items: draft.valueGrid5.items
        .filter((it) => it.title.trim())
        .map((it) => ({
          icon: it.icon.trim() || 'val-cost',
          title: it.title.trim(),
          lines: it.lines.map((x) => x.trim()).filter(Boolean),
        })),
    }
  }
  if (draft.advantagesList) {
    out.advantagesList = {
      heading: draft.advantagesList.heading.trim(),
      items: draft.advantagesList.items
        .filter((it) => it.title.trim())
        .map((it) => ({
          icon: it.icon.trim() || 'adv-legal',
          title: it.title.trim(),
          description: it.description.trim(),
        })),
    }
  }
  return out
}

export function serializeServicePagePreview(draft: ServicePageDraft): Record<string, any> {
  const out: Record<string, any> = {
    pageTitle: draft.pageTitle,
    seoDescription: draft.seoDescription,
    hero: {
      title: draft.hero.title,
      subtitle: draft.hero.subtitle,
      note: draft.hero.note,
      ctaText: draft.hero.ctaText,
      image: draft.hero.image,
      imageAlt: draft.hero.imageAlt,
      badges: draft.hero.badges.map((b) => ({
        icon: b.icon || 'smart',
        label: b.label,
      })),
    },
    cardGrid: {
      heading: draft.cardGrid.heading,
      items: draft.cardGrid.items.map((it) => ({
        icon: it.icon || 'omni-channel',
        title: it.title,
        description: it.description,
        bullets: [...it.bullets],
      })),
    },
    splits: draft.splits.map((sp) => ({
      title: sp.title,
      lines: [...sp.lines],
      image: sp.image,
      imageAlt: sp.imageAlt,
      bg: sp.bg === 'white' ? 'white' : 'gray',
      imageSide: sp.imageSide === 'left' ? 'left' : 'right',
    })),
  }
  if (draft.overviewBanner) {
    out.overviewBanner = {
      heading: draft.overviewBanner.heading,
      lines: [...draft.overviewBanner.lines],
      image: draft.overviewBanner.image,
      imageAlt: draft.overviewBanner.imageAlt,
    }
  }
  if (draft.valueGrid5) {
    out.valueGrid5 = {
      heading: draft.valueGrid5.heading,
      items: draft.valueGrid5.items.map((it) => ({
        icon: it.icon || 'val-cost',
        title: it.title,
        lines: [...it.lines],
      })),
    }
  }
  if (draft.advantagesList) {
    out.advantagesList = {
      heading: draft.advantagesList.heading,
      items: draft.advantagesList.items.map((it) => ({
        icon: it.icon || 'adv-legal',
        title: it.title,
        description: it.description,
      })),
    }
  }
  return out
}
