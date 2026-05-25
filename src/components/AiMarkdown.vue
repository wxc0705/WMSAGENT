<template>
  <div class="ai-markdown" v-html="html"></div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  content: { type: String, default: '' }
})

const html = computed(() => renderMarkdown(props.content))

const escapeHtml = (value) => String(value ?? '')
  .replace(/&/g, '&amp;')
  .replace(/</g, '&lt;')
  .replace(/>/g, '&gt;')
  .replace(/"/g, '&quot;')
  .replace(/'/g, '&#39;')

const renderInline = (value) => {
  let text = escapeHtml(value)
  text = text.replace(/`([^`]+)`/g, '<code>$1</code>')
  text = text.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
  text = text.replace(/__([^_]+)__/g, '<strong>$1</strong>')
  return text
}

const isTableDivider = (line) => /^\s*\|?\s*:?-{3,}:?\s*(\|\s*:?-{3,}:?\s*)+\|?\s*$/.test(line)

const splitTableRow = (line) => line
  .trim()
  .replace(/^\|/, '')
  .replace(/\|$/, '')
  .split('|')
  .map((cell) => cell.trim())

const renderTable = (lines, start) => {
  const headers = splitTableRow(lines[start])
  let index = start + 2
  const rows = []
  while (index < lines.length && lines[index].includes('|') && lines[index].trim()) {
    rows.push(splitTableRow(lines[index]))
    index += 1
  }

  const head = headers.map((cell) => `<th>${renderInline(cell)}</th>`).join('')
  const body = rows.map((row) => `<tr>${row.map((cell) => `<td>${renderInline(cell)}</td>`).join('')}</tr>`).join('')
  return {
    html: `<div class="md-table-wrap"><table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table></div>`,
    next: index
  }
}

const renderMarkdown = (source) => {
  const lines = String(source || '').replace(/\r\n/g, '\n').trim().split('\n')
  if (!lines.length || (lines.length === 1 && !lines[0].trim())) return ''

  const output = []
  let paragraph = []
  let listType = ''
  let inCode = false
  let codeLines = []

  const closeParagraph = () => {
    if (!paragraph.length) return
    output.push(`<p>${renderInline(paragraph.join(' '))}</p>`)
    paragraph = []
  }

  const closeList = () => {
    if (!listType) return
    output.push(`</${listType}>`)
    listType = ''
  }

  const openList = (type) => {
    if (listType === type) return
    closeParagraph()
    closeList()
    listType = type
    output.push(`<${type}>`)
  }

  const closeCode = () => {
    output.push(`<pre><code>${escapeHtml(codeLines.join('\n'))}</code></pre>`)
    codeLines = []
    inCode = false
  }

  for (let i = 0; i < lines.length; i += 1) {
    const rawLine = lines[i]
    const line = rawLine.trim()

    if (line.startsWith('```')) {
      closeParagraph()
      closeList()
      if (inCode) closeCode()
      else {
        inCode = true
        codeLines = []
      }
      continue
    }

    if (inCode) {
      codeLines.push(rawLine)
      continue
    }

    if (!line) {
      closeParagraph()
      closeList()
      continue
    }

    if (line.includes('|') && i + 1 < lines.length && isTableDivider(lines[i + 1])) {
      closeParagraph()
      closeList()
      const table = renderTable(lines, i)
      output.push(table.html)
      i = table.next - 1
      continue
    }

    const heading = /^(#{1,4})\s+(.+)$/.exec(line)
    if (heading) {
      closeParagraph()
      closeList()
      const level = Math.min(heading[1].length + 1, 5)
      output.push(`<h${level}>${renderInline(heading[2])}</h${level}>`)
      continue
    }

    const ordered = /^(\d+)\.\s+(.+)$/.exec(line)
    if (ordered) {
      openList('ol')
      output.push(`<li>${renderInline(ordered[2])}</li>`)
      continue
    }

    const unordered = /^[-*]\s+(.+)$/.exec(line)
    if (unordered) {
      openList('ul')
      output.push(`<li>${renderInline(unordered[1])}</li>`)
      continue
    }

    closeList()
    paragraph.push(line)
  }

  if (inCode) closeCode()
  closeParagraph()
  closeList()
  return output.join('')
}
</script>

<style scoped>
.ai-markdown {
  color: #1f2937;
  font-size: 14px;
  line-height: 1.78;
  word-break: break-word;
}

.ai-markdown :deep(h2),
.ai-markdown :deep(h3),
.ai-markdown :deep(h4),
.ai-markdown :deep(h5) {
  position: relative;
  margin: 22px 0 10px;
  color: #0f172a;
  font-weight: 700;
  line-height: 1.35;
}

.ai-markdown :deep(h2:first-child),
.ai-markdown :deep(h3:first-child),
.ai-markdown :deep(h4:first-child),
.ai-markdown :deep(h5:first-child) {
  margin-top: 0;
}

.ai-markdown :deep(h2) {
  padding-left: 12px;
  font-size: 18px;
}

.ai-markdown :deep(h2::before) {
  position: absolute;
  left: 0;
  top: .32em;
  width: 4px;
  height: 1em;
  border-radius: 4px;
  background: #1677ff;
  content: "";
}

.ai-markdown :deep(h3),
.ai-markdown :deep(h4),
.ai-markdown :deep(h5) {
  font-size: 15px;
}

.ai-markdown :deep(p) {
  margin: 8px 0;
}

.ai-markdown :deep(ol),
.ai-markdown :deep(ul) {
  display: grid;
  gap: 8px;
  margin: 8px 0 16px;
  padding-left: 22px;
}

.ai-markdown :deep(li) {
  padding-left: 4px;
}

.ai-markdown :deep(strong) {
  color: #0f172a;
  font-weight: 700;
}

.ai-markdown :deep(code) {
  padding: 2px 5px;
  border-radius: 5px;
  background: #eef4ff;
  color: #1d4ed8;
  font-family: Consolas, Monaco, monospace;
  font-size: .92em;
}

.ai-markdown :deep(pre) {
  overflow-x: auto;
  margin: 12px 0;
  padding: 12px;
  border: 1px solid #dbeafe;
  border-radius: 8px;
  background: #f8fbff;
}

.ai-markdown :deep(pre code) {
  padding: 0;
  background: transparent;
  color: #1f2937;
}

.ai-markdown :deep(.md-table-wrap) {
  overflow-x: auto;
  margin: 12px 0;
  border: 1px solid #e5edf7;
  border-radius: 8px;
}

.ai-markdown :deep(table) {
  width: 100%;
  border-collapse: collapse;
  background: #fff;
}

.ai-markdown :deep(th),
.ai-markdown :deep(td) {
  padding: 9px 10px;
  border-bottom: 1px solid #edf2f7;
  text-align: left;
}

.ai-markdown :deep(th) {
  background: #f8fafc;
  color: #475569;
  font-weight: 700;
}
</style>
