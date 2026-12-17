# 鑫链科技企业官网与 AI 顾问平台（Company Website + AI Agent CMS）

集 **AI 拟人化顾问领航**、**全站可视化内容管理（CMS）** 与 **CC Switch 风格多模型热切换** 于一体的现代化企业官网全栈工程，面向数字供应链、智慧仓储运输、工业物联与 AI 质检业务场景打造。

---

## 一、核心亮点

### 1. 官网前台（`website/web`）
- **AI 顾问领航 + 原版官网自由浏览双模式**
  - **模式 A（默认 · 纯全屏 AI 领航）**：首页极简浅色画布，仅呈现 3D 拟人黑球、主标题、快捷场景与悬浮输入框；访客可通过右上角「自由浏览 ↗」或与 AI 对话触发的跳转卡片无缝进入原版官网。
  - **模式 B（首屏 AI + 向下浏览官网）**：首屏 100vh AI 领航，下滑直达完整官网内容，可在后台随时切换。
  - **原版官网完整栏目**：首页轮播与业务展示、数字供应链专题矩阵（9 大专题页）、核心产品、政企客户案例、新闻中心、关于我们（含全国网点地图与发展历程）、联系我们与在线留资表单；原版官网右下角常驻「唤醒 AI 顾问」悬浮球。
- **沉浸式 AI 对话体验**
  - **连续一体化对话流**：多轮对话收纳在连续白底主容器中，内置零依赖 XSS 安全 Markdown 渲染器（完整支持标题、列表、加粗、引用、代码块与 GFM 表格），前台不暴露内部知识库文件名。
  - **粘性跟随 + 活人感黑球**：桌面端左侧黑球支持鼠标 3D 视线追踪与 `position: sticky` 同步跟随，配合底光呼吸微光与实时状态词（等待回复 / 正在匹配方案 / 正在为您解答）。
  - **防幻觉卡片推荐 + 右侧详情抽屉**：所有推荐卡片经服务端二次校验（仅推送已发布且未删除的官网内容），自动按封面图与主题去重；点击卡片不打断对话，直接从右侧滑出完整图文详情抽屉。
  - **透明底常驻追问栏 + 智能防抢滚**：支持语音输入、流式生成时「停止生成」、「新对话」；流式输出期间访客向上翻看历史时自动暂停强制滚底，并在右下角浮出「↓ 回到底部」。

### 2. 管理后台（`website/admin`）
- **零门槛 AI 智能体中心**
  - **顶部 3 步就绪引导条**：实时汇总「模型配置 → 企业知识库 → 前台展示状态」，一键直达待完成步骤。
  - **CC Switch 风格多模型热切换**：支持「OpenAI 兼容」（含 Chat Completions `/v1/chat/completions` 与 Codex 兼容的 Responses API `/v1/responses`）与「自定义」协议；支持在线拉取模型列表、一键测速与热切换，**无需修改服务器环境变量或重启 Java 服务**。
  - **企业知识库**：支持业务文档 / 常见问答 FAQ / 官网自动同步分类查看、70% 宽屏左右对照 Markdown 编辑器（内置产品与 FAQ 模板）、`.md`/`.txt` 文件导入与一键同步官网内容。
  - **全站已发布内容自动探索**：
    - **事件驱动增量同步**：CMS 发布/复原内容或单页时，事务提交后异步自动增量同步至知识库；下线或删除内容时**无条件强制清理**同步文档与切片。
    - **实时全站公开搜索**：支持按配置范围（产品、专题、案例、新闻、关于、联系）直查全站已发布内容，并支持「最新 N 条新闻 / 产品列表 / 客户案例 / 联系方式」等栏目直查意图。
  - **上下文记忆预算配置**：支持 `300K / 500K / 1M / 自定义（16K–2M）` Token 预算，按中英文加权整轮保留完整历史，上游超限时自动裁剪最早轮次重试一次。
  - **调教测试台 & 访客需求池**：标准多轮聊天调教、右侧直观展示「AI 参考依据」（标注来源为「知识库」或「全站实时探索」）、一键沉淀为 FAQ；访客需求池支持 Markdown 渲染、可视化卡片预览与「已转 FAQ」持久追踪。
- **全站 CMS 内容与版本管理**
  - 草稿与线上发布双版本严格隔离，支持版本历史回滚、实景预演工作台（同屏实时预览）、拖拽/精准位次排序、素材库与引用保护、咨询线索管理与审计日志。

---

## 二、技术栈与目录结构

| 模块 | 目录 | 核心技术栈 | 默认本地端口 |
| :--- | :--- | :--- | :--- |
| **后端服务** | `website/server` | Java 21、Spring Boot 4.1、Spring Security、Spring Session JDBC、MySQL 8、Flyway、Java 21 `HttpClient` | `8088` |
| **官网前台** | `website/web` | Vue 3、TypeScript、Vite 8、Vue Router、Canvas 3D 拟人光球 | `5173` |
| **管理后台** | `website/admin` | Vue 3、TypeScript、Vite 8、Element Plus | `5174` |
| **知识库种子** | `docs/ai-kb-seed` | 首批数字供应链、标杆案例、W300 手表与售前 FAQ Markdown 文档 | — |

```text
company-website/
├── README.md
├── docs/
│   └── ai-kb-seed/                 # 首批 AI 知识库 Markdown 种子文档
└── website/
    ├── server/                     # Spring Boot 后端（CMS + AI 引擎 + Flyway V1~V9）
    │   └── src/main/resources/
    │       ├── application.yml
    │       ├── application-local.yml.example
    │       └── db/migration/       # V1~V9 数据库迁移脚本
    ├── web/                        # 官网前台（AI 顾问领航 + 原版官网自由浏览）
    └── admin/                      # 管理后台（CMS + AI 知识库与模型热切换中心）
```

---

## 三、快速开始（本地开发）

### 1. 环境要求
- **JDK 21+**（内置 Maven Wrapper `./mvnw` / `.\mvnw.cmd`，无需额外安装 Maven）
- **Node.js 20+** 与 **npm 10+**
- **MySQL 8.0+**（建议开启默认 `utf8mb4`，支持中文 `ngram` 全文索引）

### 2. 初始化数据库与本地配置
1. 在 MySQL 中创建数据库（默认库名 `cms_dev`）及对应账号（`cms_app` 与 `cms_migrator`，或使用同一具备建表权限的账号）。
2. 复制后端本地配置模板：
   ```bash
   cp website/server/src/main/resources/application-local.yml.example \
      website/server/src/main/resources/application-local.yml
   ```
3. 编辑 `application-local.yml`（该文件已被 `.gitignore` 忽略，**切勿提交到仓库**），填入数据库密码及 32 字节 Base64 加密密钥：
   ```bash
   # 生成 32 字节 Base64 密钥（用于线索手机号与模型 API Key 的 AES-256-GCM 加密）
   openssl rand -base64 32
   ```
4. 首次空库启动需要创建初始管理员时，通过环境变量传入 `CMS_INIT_USERNAME` 与 `CMS_INIT_PASSWORD`（账号表非空后自动跳过）。

### 3. 启动三端服务

**① 启动后端（自动执行 Flyway `V1`～`V9` 迁移）**
```bash
# Windows PowerShell
cd website/server
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"

# macOS / Linux
cd website/server
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```
启动成功后访问健康检查：`http://127.0.0.1:8088/actuator/health`

**② 启动官网前台**
```bash
cd website/web
npm install
npm run dev -- --port 5173 --host 127.0.0.1
```
访问地址：`http://127.0.0.1:5173/`（原版自由浏览模式：`http://127.0.0.1:5173/?mode=browse`）

**③ 启动管理后台**
```bash
cd website/admin
npm install
npm run dev -- --port 5174 --host 127.0.0.1
```
访问地址：`http://127.0.0.1:5174/admin/`

---

## 四、后台 AI 智能体 3 步上手

1. **配置大模型（热切换）**：登录后台 →「AI 智能体 → 智能体配置 → 3. 模型配置（热切换）」→ 点击「+ 新建配置」，填写配置名称、API Key、API 请求地址与默认模型（支持一键拉取模型列表与测速），保存并启用后**立即生效**。
   - 若暂未配置任何 API Key，系统会自动进入**本地知识库兜底模式**，零报错可正常对话与推卡。
   - 如对接 Codex / OpenAI Responses API 渠道，可在「高级选项」中将接口格式切换为 `Responses API（/v1/responses）`。
2. **准备企业知识库**：进入「AI 智能体 → 企业知识库」，可点击「一键同步官网内容」或导入 `docs/ai-kb-seed/` 下的 Markdown 资料；同时在「2. 顾问人设与话术」开启「全站已发布内容自动探索」并按需设置上下文记忆预算。
3. **测试与上线**：在「AI 智能体 → 调教测试台」验证多轮问答与「AI 参考依据」来源，确认无误后在「智能体配置」点击「发布上线」即可实时同步至官网前台。

---

## 五、安全与工程红线

- **只查已发布内容**：AI 知识库同步、实时全站探索与推荐卡片校验严格限定 `deleted = 0 AND publication_status = 'PUBLISHED' AND published_json IS NOT NULL`；未发布草稿（`draft_json`）、已下线内容、咨询线索（`cms_lead`）、系统账号与审计日志绝不暴露给前台或大模型。
- **敏感凭据加密不回显**：咨询手机号与 AI 模型 API Key 均采用 `AES-256-GCM` 认证加密落库；任何接口、日志与前端页面均不回显明文 Key（前端仅展示脱敏值如 `sk-****1234`，编辑留空默认保留原密钥）。
- **权限与接口防护**：后台接口强制登录 + CSRF 校验 + `ADMIN / EDITOR` 角色隔离；公开对话与留资接口内置 IP 限流与输入清洗；模型代理地址校验协议并拦截云元数据/链路本地地址（SSRF 防护）。
- **数据库迁移纪律**：严禁修改已执行的 `V1`～`V9` Flyway 脚本，后续表结构变更必须通过新增 `V10+` 迁移脚本完成。

---

## 六、常用构建与验证命令

```bash
# 后端全量单元测试（57 项测试）
cd website/server
.\mvnw.cmd test

# 管理后台类型检查与生产构建
cd website/admin
npm run typecheck && npm run build

# 官网前台类型检查与生产构建
cd website/web
npm run typecheck && npm run build
```
