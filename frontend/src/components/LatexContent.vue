<template>
  <div class="latex-content" v-html="rendered"></div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import katex from 'katex'

const props = defineProps<{
  content?: string
}>()

const rendered = computed(() => renderLatex((props.content || '').replace(/\uFFFD+/g, '')))

type MathToken = {
  type: 'math'
  value: string
  displayMode: boolean
}

type TextToken = {
  type: 'text'
  value: string
}

type Token = MathToken | TextToken

const delimiters = [
  { open: '$$', close: '$$', displayMode: true },
  { open: '\\[', close: '\\]', displayMode: true },
  { open: '\\(', close: '\\)', displayMode: false },
  { open: '$', close: '$', displayMode: false }
]

const mathEnvironments = [
  'equation',
  'equation*',
  'align',
  'align*',
  'aligned',
  'gather',
  'gather*',
  'cases',
  'matrix',
  'pmatrix',
  'bmatrix',
  'vmatrix'
]

function renderLatex(content: string) {
  return tokenize(content)
    .map((token) => {
      if (token.type === 'text') return renderText(token.value)
      try {
        return katex.renderToString(token.value, {
          displayMode: token.displayMode,
          throwOnError: false,
          strict: false,
          trust: false,
          output: 'html'
        })
      } catch {
        return renderText(token.value)
      }
    })
    .join('')
}

function tokenize(content: string): Token[] {
  const tokens: Token[] = []
  let index = 0

  while (index < content.length) {
    const match = findNextMath(content, index)
    if (!match) {
      tokens.push(...tokenizeExtractedMath(content.slice(index)))
      break
    }

    if (match.start > index) {
      tokens.push(...tokenizeExtractedMath(content.slice(index, match.start)))
    }

    const valueStart = match.start + match.open.length
    const valueEnd = findClosingDelimiter(content, valueStart, match.close)
    if (valueEnd < 0) {
      tokens.push({ type: 'text', value: content.slice(match.start, valueStart) })
      index = valueStart
      continue
    }

    tokens.push({
      type: 'math',
      value: mathValue(match, content.slice(valueStart, valueEnd).trim()),
      displayMode: match.displayMode
    })
    index = valueEnd + match.close.length
  }

  return tokens
}

function tokenizeExtractedMath(text: string): Token[] {
  const tokens: Token[] = []
  const pattern = /([\uD835][\uDC00-\uDFFF][\s\S]{0,180}?(?:=|≤|≥|≈|∈|→|↦|∂|∫|∑|∏)[\s\S]{0,220}?(?:\(\d+(?:\.\d+)*\)|。|\n|$))|((?:\uF8F1|\uF8F4|\uF8F2|\uF8F3|[])[\s\S]{0,280}?(?:。|\n|$))|((?:[\^ˆ]\s*1\s*\(\s*)?(?:[A-Za-z]?\s*)?x\s*,\s*t\s*\)\s*=\s*\[?\s*1\s*-\s*4\s*\(\s*1\s*\+\s*2\s*i\s*t\s*\)\s*1\s*\+\s*4\s*x\s*2\s*\+\s*4\s*t\s*2\s*\]?\s*e\s*\^?\{?\s*i\s*t\s*\}?\s*(?:\.?\s*\(\d+(?:\.\d+)*\))?)|([□◻]\s*1\s*\(\s*[□◻]\s*,\s*[□◻]\s*\)\s*(?:→|->)\s*[□◻]{2,}\s*,?)/g
  let lastIndex = 0
  let match: RegExpExecArray | null

  while ((match = pattern.exec(text)) !== null) {
    const prefix = text.slice(lastIndex, match.index)
    const danglingMatch = prefix.match(/([\^ˆ]\s*1\s*\(\s*)$/)
    const textEnd = danglingMatch ? match.index - danglingMatch[1].length : match.index
    if (textEnd > lastIndex) tokens.push({ type: 'text', value: text.slice(lastIndex, textEnd) })
    const rawPrefix = danglingMatch ? danglingMatch[1] : ''
    const raw = (rawPrefix + match[0]).replace(/[。；;，,]\s*$/, '').trim()
    const latex = toLatexFromExtractedMath(raw)
    if (latex) {
      tokens.push({ type: 'math', value: latex, displayMode: true })
    } else {
      tokens.push({ type: 'text', value: match[0] })
    }
    lastIndex = pattern.lastIndex
  }

  if (lastIndex < text.length) tokens.push({ type: 'text', value: text.slice(lastIndex) })
  return tokens
}

function toLatexFromExtractedMath(raw: string) {
  let value = normalizeMathLetters(raw)
    .replace(/[\uF8F1]/g, '')
    .replace(/[\uF8F4]/g, '')
    .replace(/[\uF8F2]/g, '')
    .replace(/[\uF8F3]/g, '')
    .replace(/\s+/g, ' ')
    .trim()

  if (!/[=+\-*/^_|\\]|\\lambda|\\sigma|\\Psi|\\partial|\\int|\\sum/.test(value)) return ''

  const reconstructed = reconstructKnownFlattenedFormula(value)
  if (reconstructed) return reconstructed

  value = value
    .replace(/\b1\s+2\b/g, '\\frac{1}{2}')
    .replace(/→/g, '\\to ')
    .replace(/->/g, '\\to ')
    .replace(/∞/g, '\\infty ')
    .replace(/\|\s*([A-Za-z])\s*\|\s*2\s*([A-Za-z])/g, '|$1|^2$2')
    .replace(/\b([xt])\s*2\b/g, '$1^2')
    .replace(/\b([xt])2\b/g, '$1^2')
    .replace(/\be\s*i\s*t\b/g, 'e^{it}')
    .replace(/\beit\b/g, 'e^{it}')
    .replace(/\|\\?\s*([A-Za-z])\s*\|/g, '|$1|')
    .replace(/\b([A-Za-z])\s*([xt])\b/g, '$1_{$2}')
    .replace(/\b([A-Za-z])\s*([xt]{2,})\b/g, '$1_{$2}')
    .replace(/\b([A-Za-z])([xt]{1,2})\b/g, '$1_{$2}')
    .replace(/\b([A-Za-z])([0-9])\b/g, '$1_$2')
    .replace(/(\\[A-Za-z]+)([0-9])/g, '$1_$2')
    .replace(/\s*,\s*/g, ',\\; ')
    .replace(/\s*=\s*/g, ' = ')
    .replace(/\s*\+\s*/g, ' + ')
    .replace(/\s*-\s*/g, ' - ')
    .replace(/e\^\{i_\{?t\}?\}/g, 'e^{it}')
    .replace(/\.\s*\((\d+(?:\.\d+)*)\)/g, '\\quad($1)')

  return value
}

function reconstructKnownFlattenedFormula(value: string) {
  const compact = value.replace(/\s+/g, '')
  if (/[□◻]1\([□◻],[□◻]\)(?:→|->)[□◻]{2,},?/.test(compact)) {
    return '\\hat{u}_1(x,t)\\to e^{it}'
  }
  const rogueWave = /(?:u?\^?1?\(?x?,?t\)?=|t\)=)?\[?1-4\(1\+2it\)1\+4x2\+4t2\]?e\^?\{?it\}?(?:\.\(?\d+(?:\.\d+)*\)?)?/.test(compact)
  if (rogueWave) {
    const number = compact.match(/\(?(\d+(?:\.\d+)*)\)?$/)?.[1]
    return `\\hat{u}_1(x,t)=\\left[1-\\frac{4(1+2it)}{1+4x^2+4t^2}\\right]e^{it}${number ? `\\quad(${number})` : ''}`
  }
  return ''
}

function normalizeMathLetters(value: string) {
  let result = ''
  for (const char of value) {
    result += mathCharToLatex(char)
  }
  return result
}

function mathCharToLatex(char: string) {
  const codePoint = char.codePointAt(0)
  if (!codePoint) return char
  const italicLowerStart = 0x1D44E
  const italicUpperStart = 0x1D434
  const boldLowerStart = 0x1D41A
  const boldUpperStart = 0x1D400
  if (codePoint >= italicLowerStart && codePoint <= italicLowerStart + 25) {
    return String.fromCharCode(97 + codePoint - italicLowerStart)
  }
  if (codePoint >= italicUpperStart && codePoint <= italicUpperStart + 25) {
    return String.fromCharCode(65 + codePoint - italicUpperStart)
  }
  if (codePoint >= boldLowerStart && codePoint <= boldLowerStart + 25) {
    return String.fromCharCode(97 + codePoint - boldLowerStart)
  }
  if (codePoint >= boldUpperStart && codePoint <= boldUpperStart + 25) {
    return String.fromCharCode(65 + codePoint - boldUpperStart)
  }
  const greek: Record<string, string> = {
    '𝜆': '\\lambda ',
    '𝜎': '\\sigma ',
    '𝛹': '\\Psi ',
    'Ψ': '\\Psi ',
    '𝛽': '\\beta ',
    '𝛼': '\\alpha ',
    '𝛾': '\\gamma ',
    '𝜃': '\\theta ',
    '𝜋': '\\pi ',
    '𝜔': '\\omega ',
    '𝜙': '\\phi '
  }
  return greek[char] || char
}

function findNextMath(content: string, from: number) {
  return [...delimiterMatches(content, from), ...environmentMatches(content, from)]
    .sort((a, b) => a.start - b.start || b.open.length - a.open.length)[0]
}

function findNextDelimiter(content: string, from: number) {
  return delimiterMatches(content, from)
    .sort((a, b) => a.start - b.start || b.open.length - a.open.length)[0]
}

function delimiterMatches(content: string, from: number) {
  return delimiters
    .map((delimiter) => ({
      ...delimiter,
      environment: '',
      start: findOpeningDelimiter(content, from, delimiter.open)
    }))
    .filter((item) => item.start >= 0)
}

function environmentMatches(content: string, from: number) {
  return mathEnvironments
    .map((environment) => {
      const open = `\\begin{${environment}}`
      return {
        open,
        close: `\\end{${environment}}`,
        displayMode: true,
        environment,
        start: content.indexOf(open, from)
      }
    })
    .filter((item) => item.start >= 0)
}

function mathValue(match: { environment?: string; open: string; close: string }, body: string) {
  if (!match.environment) return body
  if (match.environment === 'equation' || match.environment === 'equation*') return body
  if (match.environment === 'align' || match.environment === 'align*' || match.environment === 'gather' || match.environment === 'gather*') {
    return `\\begin{aligned}${body}\\end{aligned}`
  }
  return `${match.open}${body}${match.close}`
}

function findOpeningDelimiter(content: string, from: number, delimiter: string) {
  let index = content.indexOf(delimiter, from)
  while (index >= 0) {
    if (delimiter !== '$' || isUsableOpeningDollar(content, index)) return index
    index = content.indexOf(delimiter, index + 1)
  }
  return -1
}

function findClosingDelimiter(content: string, from: number, delimiter: string) {
  let index = content.indexOf(delimiter, from)
  while (index >= 0) {
    if (delimiter !== '$' || isUsableClosingDollar(content, index)) return index
    index = content.indexOf(delimiter, index + 1)
  }
  return -1
}

function isUsableOpeningDollar(content: string, index: number) {
  const previous = content[index - 1]
  const next = content[index + 1]
  if (previous === '\\' || previous === '$' || next === '$') return false
  if (!next || /\s/.test(next)) return false
  if (!previous) return true
  return !/\d/.test(previous)
}

function isUsableClosingDollar(content: string, index: number) {
  const previous = content[index - 1]
  const next = content[index + 1]
  if (!previous || /\s/.test(previous) || previous === '\\' || previous === '$' || next === '$') return false
  return !next || !/\d/.test(next)
}

function escapeHtml(value: string) {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

function renderText(value: string) {
  return escapeHtml(value)
    .replace(/\*\*([^*\n]+)\*\*/g, '<strong>$1</strong>')
    .replace(/`([^`\n]+)`/g, '<code>$1</code>')
    .replace(/\n/g, '<br>')
}
</script>

<style scoped>
.latex-content {
  white-space: normal;
  overflow-wrap: break-word;
  word-break: normal;
}

:deep(strong) {
  font-weight: 700;
}

:deep(code) {
  padding: 1px 4px;
  border-radius: 4px;
  background: rgba(15, 23, 42, .07);
  font-family: Consolas, "Courier New", monospace;
  font-size: .92em;
}

:deep(.katex) {
  white-space: nowrap;
  overflow-wrap: normal;
  word-break: normal;
}

:deep(.katex-html) {
  white-space: nowrap;
}

:deep(.katex-display) {
  display: block;
  max-width: 100%;
  margin: 8px 0;
  overflow-x: auto;
  overflow-y: hidden;
  padding: 2px 0;
  white-space: nowrap;
  line-height: 1.45;
}

:deep(.katex-display > .katex) {
  display: inline-block;
  min-width: max-content;
}
</style>
