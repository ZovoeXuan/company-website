function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

function isSafeLinkUrl(rawUrl: string): boolean {
  const trimmed = rawUrl.trim()
  if (!trimmed) return false
  if (trimmed.startsWith('/') && !trimmed.startsWith('//')) return true
  return /^https?:\/\//i.test(trimmed)
}

function sanitizeHrefAttr(rawUrl: string): string {
  return rawUrl
    .trim()
    .replace(/&/g, '&amp;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
}

function renderInlineMarkdown(raw: string): string {
  const codeTokens: string[] = []
  const withCodePlaceholders = raw.replace(/`([^`\n]+)`/g, (_m, code: string) => {
    const idx = codeTokens.length
    codeTokens.push(`<code>${escapeHtml(code)}</code>`)
    return `\uE000CODE_${idx}\uE001`
  })

  let out = escapeHtml(withCodePlaceholders)

  // Safe links: [label](url)
  out = out.replace(/\[([^\]\n]+)\]\(([^)\s]+)\)/g, (_m, label: string, url: string) => {
    if (!isSafeLinkUrl(url)) return label
    const href = sanitizeHrefAttr(url)
    const external = /^https?:\/\//i.test(url.trim())
    return external
      ? `<a href="${href}" target="_blank" rel="noopener noreferrer">${label}</a>`
      : `<a href="${href}">${label}</a>`
  })

  // Bold (**text** or __text__)
  out = out.replace(/\*\*([^*\n]+?)\*\*/g, '<strong>$1</strong>')
  out = out.replace(/__([^_\n]+?)__/g, '<strong>$1</strong>')

  // Italic (*text* or _text_)
  out = out.replace(/(^|[^\w*])\*([^*\n]+?)\*(?=[^\w*]|$)/g, '$1<em>$2</em>')
  out = out.replace(/(^|[^\w_])_([^_\n]+?)_(?=[^\w_]|$)/g, '$1<em>$2</em>')

  // Restore inline code
  out = out.replace(/\uE000CODE_(\d+)\uE001/g, (_m, idxStr: string) => {
    return codeTokens[Number(idxStr)] ?? ''
  })

  return out
}

function splitTableRow(rawLine: string): string[] {
  let s = rawLine.trim()
  if (s.startsWith('|')) s = s.slice(1)
  if (s.endsWith('|') && !s.endsWith('\\|')) s = s.slice(0, -1)

  const cells: string[] = []
  let current = ''
  for (let i = 0; i < s.length; i++) {
    const ch = s[i]
    if (ch === '\\' && i + 1 < s.length && s[i + 1] === '|') {
      current += '|'
      i++
      continue
    }
    if (ch === '|') {
      cells.push(current.trim())
      current = ''
    } else {
      current += ch
    }
  }
  cells.push(current.trim())
  return cells
}

function parseTableAlignments(rawLine: string): Array<'left' | 'center' | 'right'> | null {
  if (!rawLine.includes('|') && !rawLine.includes('-')) return null
  const trimmed = rawLine.trim()
  if (!trimmed.includes('|')) return null
  const cells = splitTableRow(trimmed)
  if (cells.length === 0) return null
  const aligns: Array<'left' | 'center' | 'right'> = []
  for (const cell of cells) {
    if (!/^:?-{2,}:?$/.test(cell)) return null
    if (cell.startsWith(':') && cell.endsWith(':')) aligns.push('center')
    else if (cell.endsWith(':')) aligns.push('right')
    else aligns.push('left')
  }
  return aligns
}

/**
 * 零依赖 XSS 安全 Markdown 渲染器：
 * 先对原始文本执行 HTML 实体转义，再解析标题、表格、列表、引用、代码块、分割线、加粗/斜体及安全白名单链接。
 */
export function renderSafeMarkdown(raw: string): string {
  if (!raw) return ''
  const normalized = raw.replace(/\r\n/g, '\n')
  const lines = normalized.split('\n')

  const blocks: string[] = []
  let paraLines: string[] = []
  let quoteLines: string[] = []
  let listType: 'ul' | 'ol' | null = null
  let listItems: string[] = []
  let inFence = false
  let fenceLines: string[] = []

  function flushParagraph() {
    if (paraLines.length === 0) return
    blocks.push(`<p>${paraLines.map((l) => renderInlineMarkdown(l)).join('<br />')}</p>`)
    paraLines = []
  }

  function flushQuote() {
    if (quoteLines.length === 0) return
    blocks.push(`<blockquote>${quoteLines.map((l) => renderInlineMarkdown(l)).join('<br />')}</blockquote>`)
    quoteLines = []
  }

  function flushList() {
    if (!listType || listItems.length === 0) {
      listType = null
      listItems = []
      return
    }
    const tag = listType
    blocks.push(`<${tag}>${listItems.map((it) => `<li>${renderInlineMarkdown(it)}</li>`).join('')}</${tag}>`)
    listType = null
    listItems = []
  }

  function flushOpenTextBlocks() {
    flushParagraph()
    flushQuote()
    flushList()
  }

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i]
    const trimmed = line.trim()

    if (trimmed.startsWith('```')) {
      if (inFence) {
        blocks.push(`<pre><code>${escapeHtml(fenceLines.join('\n'))}</code></pre>`)
        inFence = false
        fenceLines = []
      } else {
        flushOpenTextBlocks()
        inFence = true
        fenceLines = []
      }
      continue
    }

    if (inFence) {
      fenceLines.push(line)
      continue
    }

    if (!trimmed) {
      flushOpenTextBlocks()
      continue
    }

    // GFM Markdown table: header row + |---| separator row + body rows
    if (trimmed.includes('|') && i + 1 < lines.length) {
      const aligns = parseTableAlignments(lines[i + 1])
      if (aligns) {
        const headers = splitTableRow(line)
        const colCount = Math.max(headers.length, aligns.length)
        flushOpenTextBlocks()

        const thHtml = Array.from({ length: colCount }, (_, ci) => {
          const align = aligns[ci] || 'left'
          return `<th style="text-align:${align}">${renderInlineMarkdown(headers[ci] ?? '')}</th>`
        }).join('')

        const bodyRows: string[] = []
        let r = i + 2
        while (r < lines.length) {
          const rowLine = lines[r]
          const rowTrimmed = rowLine.trim()
          if (
            !rowTrimmed ||
            !rowTrimmed.includes('|') ||
            rowTrimmed.startsWith('```') ||
            /^\s*#{1,4}(?!#)/.test(rowLine) ||
            /^(?:-{3,}|\*{3,}|_{3,})$/.test(rowTrimmed)
          ) {
            break
          }
          const cells = splitTableRow(rowLine)
          const tdHtml = Array.from({ length: colCount }, (_, ci) => {
            const align = aligns[ci] || 'left'
            return `<td style="text-align:${align}">${renderInlineMarkdown(cells[ci] ?? '')}</td>`
          }).join('')
          bodyRows.push(`<tr>${tdHtml}</tr>`)
          r++
        }

        const tbodyHtml = bodyRows.length > 0 ? `<tbody>${bodyRows.join('')}</tbody>` : ''
        blocks.push(
          `<div class="md-table-wrap"><table><thead><tr>${thHtml}</tr></thead>${tbodyHtml}</table></div>`,
        )
        i = r - 1
        continue
      }
    }

    if (/^(?:-{3,}|\*{3,}|_{3,})$/.test(trimmed)) {
      flushOpenTextBlocks()
      blocks.push('<hr />')
      continue
    }

    const headingMatch = line.match(/^\s*(#{1,4})(?!#)\s*(.+?)\s*$/)
    if (headingMatch) {
      flushOpenTextBlocks()
      const level = Math.min(4, Math.max(1, headingMatch[1].length))
      blocks.push(`<h${level}>${renderInlineMarkdown(headingMatch[2])}</h${level}>`)
      continue
    }

    const quoteMatch = line.match(/^\s*>\s?(.*)$/)
    if (quoteMatch) {
      flushParagraph()
      flushList()
      quoteLines.push(quoteMatch[1])
      continue
    }

    const ulMatch = line.match(/^\s*[-*+]\s+(.+)$/)
    if (ulMatch) {
      flushParagraph()
      flushQuote()
      if (listType && listType !== 'ul') flushList()
      listType = 'ul'
      listItems.push(ulMatch[1])
      continue
    }

    const olMatch = line.match(/^\s*\d+[.)]\s+(.+)$/)
    if (olMatch) {
      flushParagraph()
      flushQuote()
      if (listType && listType !== 'ol') flushList()
      listType = 'ol'
      listItems.push(olMatch[1])
      continue
    }

    flushQuote()
    flushList()
    paraLines.push(trimmed)
  }

  if (inFence && fenceLines.length > 0) {
    blocks.push(`<pre><code>${escapeHtml(fenceLines.join('\n'))}</code></pre>`)
  }
  flushOpenTextBlocks()

  return blocks.join('')
}
