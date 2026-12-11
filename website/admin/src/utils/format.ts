import type { FieldErrorItem } from '@/api/http'

interface ApiErrorLike {
  status: number
  code: string
  message: string
  requestId?: string
  fieldErrors?: FieldErrorItem[]
}

function isApiErrorLike(error: unknown): error is ApiErrorLike {
  if (!(error instanceof Error)) return false
  const candidate = error as Partial<ApiErrorLike>
  return typeof candidate.status === 'number' && typeof candidate.code === 'string'
}

/** 将 ISO / LocalDateTime 字符串统一格式化为本地 YYYY-MM-DD HH:mm:ss */
export function formatTime(raw?: string | null): string {
  if (!raw) return '-'
  const parsed = new Date(raw)
  if (Number.isNaN(parsed.getTime())) {
    return raw.replace('T', ' ').slice(0, 19)
  }
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${parsed.getFullYear()}-${pad(parsed.getMonth() + 1)}-${pad(parsed.getDate())} ${pad(parsed.getHours())}:${pad(parsed.getMinutes())}:${pad(parsed.getSeconds())}`
}

/** 将字节数格式化为易读体积 */
export function formatSize(bytes?: number | null): string {
  if (!bytes || bytes <= 0) return '0 B'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

/** 统一格式化后台接口错误（拼接字段校验详情与 requestId） */
export function formatApiError(error: unknown, fallback = '操作失败，请重试'): string {
  if (isApiErrorLike(error)) {
    const details = error.fieldErrors?.map((item) => `${item.field}：${item.message}`).join('；')
    const base = details ? `${error.message}（${details}）` : error.message
    return error.requestId ? `${base} [${error.requestId}]` : base
  }
  if (error instanceof Error && error.message) {
    return error.message
  }
  return fallback
}

/**
 * CSV 单元格安全转义：
 * 1. 防范 Excel / WPS 公式注入（以 = + - @ \t \r 开头时前置单引号）；
 * 2. 遵循 RFC 4180 双引号转义。
 */
export function escapeCsvCell(value: unknown): string {
  let str = value === null || value === undefined ? '' : String(value)
  if (/^[=+\-@\t\r]/.test(str)) {
    str = `'${str}`
  }
  if (/[",\r\n]/.test(str)) {
    str = `"${str.replace(/"/g, '""')}"`
  }
  return str
}

/** 将 YYYY-MM-DD 本地日期转换为后端可解析的 UTC ISO 时间边界 */
export function toUtcDateBoundary(dateStr: string, endOfDay = false): string {
  const trimmed = dateStr.trim()
  if (!/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) return trimmed
  const [y, m, d] = trimmed.split('-').map(Number)
  const dt = endOfDay
    ? new Date(y!, (m! - 1), d!, 23, 59, 59, 999)
    : new Date(y!, (m! - 1), d!, 0, 0, 0, 0)
  return dt.toISOString()
}

/** 获取当前本地日期 YYYY-MM-DD（避免 toISOString 跨零点偏移） */
export function todayLocalDate(): string {
  const now = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

const ALLOWED_TAGS = new Set([
  'P', 'BR', 'H2', 'H3', 'H4', 'STRONG', 'B', 'EM', 'I', 'U', 'S',
  'UL', 'OL', 'LI', 'BLOCKQUOTE', 'PRE', 'CODE', 'A', 'IMG', 'VIDEO',
  'TABLE', 'THEAD', 'TBODY', 'TR', 'TH', 'TD', 'HR', 'SPAN', 'DIV', 'FIGURE', 'FIGCAPTION',
])

const BASE = import.meta.env?.VITE_API_BASE ?? ''

export function isVideoMediaUrl(raw?: string | null): boolean {
  if (!raw) return false
  const s = raw.trim().toLowerCase()
  return s.endsWith('#video') || /\.(mp4|webm)(?:$|\?|#)/.test(s)
}

export function adminMediaPreviewUrl(raw?: string | null): string {
  if (!raw) return ''
  const trimmed = raw.trim()
  const m = trimmed.match(/^\/api\/(?:public|admin)\/media\/(\d+)(?:\/file)?(#video)?$/)
  if (m && m[1]) {
    return `${BASE}/api/admin/media/${m[1]}/file${m[2] ?? ''}`
  }
  return trimmed
}

export function pickedMediaPublicUrl(media: { id: string | number; mediaType?: string }): string {
  return `/api/public/media/${media.id}${media.mediaType === 'VIDEO' ? '#video' : ''}`
}

/**
 * 后台预览专用 DOMParser 级 HTML 净化器：
 * - 仅放行安全排版标签，剥离 script/iframe/style/事件处理器与 javascript: 链接；
 * - 自动将受控图片 <img data-media-id="X"> 的 src 改写为后台鉴权预览地址 /api/admin/media/X/file，
 *   支持未发布草稿中正常预览刚上传的图片。
 */
export function sanitizePreviewHtml(rawHtml?: string | null): string {
  if (!rawHtml || !rawHtml.trim()) return ''
  if (typeof DOMParser === 'undefined') return ''

  const doc = new DOMParser().parseFromString(rawHtml, 'text/html')

  function cleanNode(node: Node) {
    const children = Array.from(node.childNodes)
    for (const child of children) {
      if (child.nodeType === Node.ELEMENT_NODE) {
        const el = child as HTMLElement
        const tag = el.tagName.toUpperCase()
        if (!ALLOWED_TAGS.has(tag)) {
          if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'IFRAME' || tag === 'OBJECT' || tag === 'EMBED') {
            el.remove()
          } else {
            cleanNode(el)
            el.replaceWith(...Array.from(el.childNodes))
          }
          continue
        }

        // 剥离所有不安全属性，仅保留受控尺寸与对齐 data-* 属性
        for (const attr of Array.from(el.attributes)) {
          const name = attr.name.toLowerCase()
          if (name.startsWith('on') || name === 'style' || name === 'srcdoc') {
            el.removeAttribute(attr.name)
            continue
          }
          if (tag === 'A' && name === 'href') {
            const val = attr.value.trim()
            if (!/^(https?:\/\/|mailto:|\/(?!\/))/i.test(val)) {
              el.removeAttribute('href')
            } else {
              el.setAttribute('target', '_blank')
              el.setAttribute('rel', 'noopener noreferrer')
            }
          } else if (tag === 'IMG' || tag === 'VIDEO') {
            const allowedAttrs =
              tag === 'VIDEO'
                ? ['src', 'data-media-id', 'data-width', 'data-align', 'width', 'height', 'controls', 'playsinline', 'preload', 'muted', 'loop']
                : ['src', 'alt', 'data-media-id', 'data-width', 'data-align', 'width', 'height']
            if (!allowedAttrs.includes(name)) {
              el.removeAttribute(attr.name)
            }
          } else if (tag === 'FIGURE') {
            if (!['data-width', 'data-align'].includes(name)) {
              el.removeAttribute(attr.name)
            }
          } else if (tag === 'P' || tag === 'H2' || tag === 'H3' || tag === 'H4') {
            if (name !== 'data-align') {
              el.removeAttribute(attr.name)
            }
          } else if (tag === 'A') {
            if (!['href', 'target', 'rel', 'title'].includes(name)) {
              el.removeAttribute(attr.name)
            }
          } else if (tag === 'TD' || tag === 'TH') {
            if (!['colspan', 'rowspan'].includes(name)) {
              el.removeAttribute(attr.name)
            }
          } else {
            el.removeAttribute(attr.name)
          }
        }

        if (tag === 'IMG' || tag === 'VIDEO') {
          const mediaId = (el.getAttribute('data-media-id') || '').trim()
          if (/^\d+$/.test(mediaId)) {
            el.setAttribute('src', `${BASE}/api/admin/media/${mediaId}/file`)
            if (tag === 'VIDEO') {
              el.setAttribute('controls', 'controls')
              el.setAttribute('playsinline', 'playsinline')
            }
          } else {
            const src = (el.getAttribute('src') || '').trim()
            const match = src.match(/^\/api\/(?:public|admin)\/media\/(\d+)(?:\/file)?(?:#video)?$/)
            if (match && match[1]) {
              el.setAttribute('data-media-id', match[1])
              el.setAttribute('src', `${BASE}/api/admin/media/${match[1]}/file`)
              if (tag === 'VIDEO') {
                el.setAttribute('controls', 'controls')
                el.setAttribute('playsinline', 'playsinline')
              }
            } else {
              el.remove()
              continue
            }
          }
        }

        cleanNode(el)
      }
    }
  }

  cleanNode(doc.body)
  return doc.body.innerHTML
}
