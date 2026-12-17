/**
 * 零依赖 XSS 安全 Markdown 渲染器：
 * 先对全部原文执行 HTML 实体转义，再仅还原白名单内安全排版标签与 http(s)/站内相对链接。
 */
function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

function renderInline(escapedLine: string): string {
  let out = escapedLine
  // Inline code
  out = out.replace(/`([^`]+)`/g, '<code>$1</code>')
  // Links [label](url) - allow http(s) or relative /
  out = out.replace(/\[([^\]]+)]\(([^)]+)\)/g, (_m, label: string, url: string) => {
    const cleanUrl = url.trim()
    if (/^(https?:\/\/|\/)/i.test(cleanUrl)) {
      const target = cleanUrl.startsWith('/') ? '' : ' target="_blank" rel="noopener noreferrer"'
      return `<a href="${cleanUrl}"${target}>${label}</a>`
    }
    return label
  })
  // Bold **text**
  out = out.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
  // Italic *text*
  out = out.replace(/(^|[^*])\*([^*\n]+)\*/g, '$1<em>$2</em>')
  return out
}

export function renderSafeMarkdown(raw: string | null | undefined): string {
  if (!raw || !raw.trim()) return ''
  const normalized = raw.replace(/\r\n?/g, '\n')
  const lines = normalized.split('\n')

  const html: string[] = []
  let inUl = false
  let inOl = false
  let inCode = false
  let codeLines: string[] = []

  const closeLists = () => {
    if (inUl) {
      html.push('</ul>')
      inUl = false
    }
    if (inOl) {
      html.push('</ol>')
      inOl = false
    }
  }

  for (const rawLine of lines) {
    if (rawLine.trim().startsWith('```')) {
      closeLists()
      if (!inCode) {
        inCode = true
        codeLines = []
      } else {
        html.push(`<pre class="md-pre"><code>${escapeHtml(codeLines.join('\n'))}</code></pre>`)
        inCode = false
        codeLines = []
      }
      continue
    }
    if (inCode) {
      codeLines.push(rawLine)
      continue
    }

    const trimmed = rawLine.trim()
    if (!trimmed) {
      closeLists()
      continue
    }

    // Horizontal rule
    if (/^[-*_]{3,}$/.test(trimmed)) {
      closeLists()
      html.push('<hr />')
      continue
    }

    // Headings
    const hMatch = trimmed.match(/^(#{1,4})\s+(.+)$/)
    if (hMatch) {
      closeLists()
      const level = Math.min(4, Math.max(1, hMatch[1]!.length))
      html.push(`<h${level}>${renderInline(escapeHtml(hMatch[2]!))}</h${level}>`)
      continue
    }

    // Blockquote
    if (trimmed.startsWith('> ')) {
      closeLists()
      html.push(`<blockquote>${renderInline(escapeHtml(trimmed.slice(2)))}</blockquote>`)
      continue
    }

    // Unordered list
    const ulMatch = trimmed.match(/^[-*•]\s+(.+)$/)
    if (ulMatch) {
      if (inOl) {
        html.push('</ol>')
        inOl = false
      }
      if (!inUl) {
        html.push('<ul>')
        inUl = true
      }
      html.push(`<li>${renderInline(escapeHtml(ulMatch[1]!))}</li>`)
      continue
    }

    // Ordered list
    const olMatch = trimmed.match(/^\d+[.)、]\s+(.+)$/)
    if (olMatch) {
      if (inUl) {
        html.push('</ul>')
        inUl = false
      }
      if (!inOl) {
        html.push('<ol>')
        inOl = true
      }
      html.push(`<li>${renderInline(escapeHtml(olMatch[1]!))}</li>`)
      continue
    }

    closeLists()
    html.push(`<p>${renderInline(escapeHtml(trimmed))}</p>`)
  }

  if (inCode && codeLines.length) {
    html.push(`<pre class="md-pre"><code>${escapeHtml(codeLines.join('\n'))}</code></pre>`)
  }
  closeLists()
  return html.join('\n')
}

export function stripMarkdownPlainText(raw: string | null | undefined, maxLen = 120): string {
  if (!raw) return ''
  const plain = raw
    .replace(/```[\s\S]*?```/g, ' ')
    .replace(/^#{1,6}\s+/gm, '')
    .replace(/\*\*([^*]+)\*\*/g, '$1')
    .replace(/\*([^*]+)\*/g, '$1')
    .replace(/`([^`]+)`/g, '$1')
    .replace(/\[([^\]]+)]\([^)]+\)/g, '$1')
    .replace(/^\s*[-*•>\d.)、]+\s+/gm, '')
    .replace(/\s+/g, ' ')
    .trim()
  return plain.length > maxLen ? `${plain.slice(0, maxLen)}…` : plain
}
