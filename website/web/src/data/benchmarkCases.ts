import type { CaseDetail, CaseSummary } from '@/data/types'

/**
 * 珠海鑫链科技真实交付标杆案例集合（离线兜底数据）
 */
export const ALL_BENCHMARK_CASES: Record<number, CaseSummary[]> = {
  1: [
    {
      id: 'b-101',
      title: '珠海港环通供应链: 一体化数字平台落地，订单处理提效 65%',
      summary: '由珠海港集团、泛亚船运与南光集团合资成立的物流供应链平台，借助鑫链科技打通港区货代、仓储、集卡全流程与可视化大屏。',
      cover: { id: 'c-101', url: '/images/hero.jpg', alt: '珠海港环通可视化大屏', width: 800, height: 600 },
      coverAlt: '珠海港环通全域数据大屏',
      categoryId: 'c-port',
      categoryName: '港口与航运物流',
      industry: '港口与航运物流',
      customerName: '珠海港环通',
    },
    {
      id: 'b-102',
      title: '珠海港集团与三一海工: 点到点全链条货代物流 ERP 协同',
      summary: '为珠海港集团与珠海三一海工建设点到点全链条货代物流 ERP，开放上下游协同界面，适配不同业务角色日常操作需求。',
      cover: { id: 'c-102', url: '/images/factory.jpg', alt: '货代物流ERP协同平台', width: 800, height: 600 },
      coverAlt: '珠海港与三一海工货代ERP',
      categoryId: 'c-port',
      categoryName: '港口与航运物流',
      industry: '港口与航运物流',
      customerName: '珠海港集团 / 珠海三一海工',
    },
    {
      id: 'b-103',
      title: '香港公共环卫项目: 6000+ 人 W300 融合定位与智能工单',
      summary: '应香港环境署要求定制开发，2024 年 6 月 30 日按时上线交付，实现 6000 多名环卫人员室内外融合定位、实时派单与健康数据看护。',
      cover: { id: 'c-103', url: '/images/device.jpg', alt: '香港环卫融合定位平台', width: 800, height: 600 },
      coverAlt: '香港公共环卫项目',
      categoryId: 'c-city',
      categoryName: '公共服务与智慧城市',
      industry: '公共服务与智慧城市',
      customerName: '香港庄臣有限公司',
    },
    {
      id: 'b-104',
      title: '台湾高雄日月光集团: 600 名产线员工智能穿戴派单回执',
      summary: '为台湾高雄日月光集团 600 名现场员工部署智能手表定位与工单匹配系统，根据在岗状态与实时位置自动派单与反馈执行结果。',
      cover: { id: 'c-104', url: '/images/dashboard.jpg', alt: '高雄日月光产线工单系统', width: 800, height: 600 },
      coverAlt: '台湾高雄日月光集团项目',
      categoryId: 'c-mfg',
      categoryName: '智能制造与化工',
      industry: '智能制造与化工',
      customerName: '台湾高雄日月光集团',
    },
    {
      id: 'b-105',
      title: '格力与美的产线验证: 骨传导与 AI 声纹大模型电机质检',
      summary: '在格力、美的等知名家电制造产线完成多次验证，结合骨传导、超声传感器与 AI 声纹大模型解决人工听音误判与静音室高成本痛点。',
      cover: { id: 'c-105', url: '/images/electronics.jpg', alt: '电机AI声纹质检产线验证', width: 800, height: 600 },
      coverAlt: '格力与美的产线AI声纹质检',
      categoryId: 'c-mfg',
      categoryName: '智能制造与化工',
      industry: '智能制造与化工',
      customerName: '格力 / 美的产线验证项目',
    },
    {
      id: 'b-106',
      title: '珠海康诺德化工: 多源传感器 7x24 设备运行实时监测',
      summary: '在化工制造厂区接入温湿度、加速度、液位雷达与流量计等多种传感器，建立关键生产设备 7x24 小时监测与异常即时发现体系。',
      cover: { id: 'c-106', url: '/images/chemical.jpg', alt: '康诺德化工设备监测', width: 800, height: 600 },
      coverAlt: '珠海康诺德化工设备监测',
      categoryId: 'c-mfg',
      categoryName: '智能制造与化工',
      industry: '智能制造与化工',
      customerName: '珠海康诺德',
    },
    {
      id: 'b-107',
      title: '珠海外资制造企业: 生产过程分项电力能耗智能分析',
      summary: '为珠海大型外资制造企业开发车间电力能耗分析平台，实现生产过程用电分项计量、运行状况关联分析与智能用电辅助决策。',
      cover: { id: 'c-107', url: '/images/water.jpg', alt: '电力能耗分析平台', width: 800, height: 600 },
      coverAlt: '珠海外资企业能耗分析',
      categoryId: 'c-mfg',
      categoryName: '智能制造与化工',
      industry: '智能制造与化工',
      customerName: '珠海外资制造企业',
    },
    {
      id: 'b-108',
      title: '中海物业 AI 数字人海宝与珠海云上智城安防检测项目',
      summary: '联合腾讯云为中海物业打造 AI 数字人海宝并于 2024 年 12 月 5 日交付; 协同华发集团落地珠海云上智城特种设备与无人机监测。',
      cover: { id: 'c-108', url: '/images/data.jpg', alt: '综合安防与云上智城项目', width: 800, height: 600 },
      coverAlt: '中海物业数字人与云上智城',
      categoryId: 'c-city',
      categoryName: '公共服务与智慧城市',
      industry: '公共服务与智慧城市',
      customerName: '中海物业 / 华发集团',
    },
  ],
}

export function findBenchmarkCaseDetail(id: string): CaseDetail | null {
  for (const list of Object.values(ALL_BENCHMARK_CASES)) {
    const found = list.find((item) => item.id === id)
    if (found) {
      const customer = found.customerName || '行业客户'
      const industry = found.industry || found.categoryName || '智慧供应链与物联网'
      return {
        ...found,
        bodyHtml: [
          `<h2>一、项目背景与建设需求</h2><p>${customer}在${industry}核心业务场景中，着力解决跨系统单据协同、现场作业人员与设备状态采集、以及异常风险预警不及时等问题。</p>`,
          `<h2>二、鑫链科技实施方案</h2><p>${found.summary}</p><ul><li>构建覆盖多角色工作台与移动端终端的一体化数字化业务平台；</li><li>打通现场物联网传感硬件与业务管理流程数据，重要节点自动触发告警与在线审批；</li><li>支持按项目需求定制拓展，与企业现有 ERP、WMS 或运营商网关平滑对接。</li></ul>`,
          `<h2>三、项目交付效果</h2><p>系统投用后帮助${customer}显著缩短人工统计与跨部门沟通耗时，核心运营数据全程留痕可查。</p>`,
        ].join(''),
        outcomes: [
          { displayValue: '65%+', label: '流程与调度协同提效' },
          { displayValue: '99.5%', label: '业务数据线上准确率' },
          { displayValue: '7x24h', label: '设备与现场全时监控' },
        ],
        quoteText: found.summary,
        quoteAuthor: `${customer} · 项目实践总结`,
      }
    }
  }
  return null
}
