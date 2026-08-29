<template>
  <div class="page documents-page">
    <div class="toolbar">
      <div>
        <h1>我的知识库</h1>
        <p class="muted">文档只保存在当前账户下，用于个人问答检索。</p>
      </div>
      <div class="actions">
        <el-button type="primary" @click="qaOpen = true">开启问答</el-button>
        <el-button :loading="syncingChunks" @click="syncOldChunks">同步切片</el-button>
        <el-upload :show-file-list="false" :http-request="upload">
          <el-button>上传文档</el-button>
        </el-upload>
      </div>
    </div>
    <div v-if="qaOpen" class="qa-card" :style="qaCardStyle">
      <div class="qa-head" @pointerdown="startQaDrag">
        <div>
          <h3>知识库问答</h3>
          <p class="muted">AI 仅基于当前账户的知识库内容回答。</p>
        </div>
        <div class="qa-actions">
          <div class="qa-knowledge-toggle">
            <span>知识库</span>
            <el-switch v-model="qaUseKnowledgeBase" size="small" />
          </div>
          <el-button text @click="toggleQaHistory">历史</el-button>
          <el-button text @click="newQaSession">新会话</el-button>
          <el-button text @click="qaOpen = false">关闭</el-button>
        </div>
      </div>
      <div class="qa-body" :class="{ 'history-open': qaHistoryOpen }">
        <div v-if="qaHistoryOpen" class="qa-history">
          <div v-if="!qaSessions.length" class="qa-history-empty">暂无历史</div>
          <button
            v-for="session in qaSessions"
            :key="session.id"
            class="qa-history-item"
            :class="{ active: session.id === qaSessionId }"
            @click="loadQaSession(session.id)"
          >
            <span class="qa-history-delete" title="删除会话" @click.stop="deleteQaSession(session.id)">×</span>
            <span>{{ session.title }}</span>
            <small>{{ formatShortTime(session.createdAt) }}</small>
          </button>
        </div>
        <div class="qa-messages">
          <div v-for="(message, index) in qaMessages" :key="index" class="qa-message" :class="message.role">
            <div class="qa-role">{{ message.role === 'user' ? '我' : 'AI' }}</div>
            <div class="qa-content">
              <template v-for="(block, blockIndex) in messageBlocks(message.content)" :key="blockIndex">
                <table v-if="block.type === 'table'" class="qa-table">
                  <thead>
                    <tr>
                      <th v-for="(cell, cellIndex) in block.headers" :key="cellIndex">
                        <LatexContent :content="cell" />
                      </th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="(row, rowIndex) in block.rows" :key="rowIndex">
                      <td v-for="(cell, cellIndex) in row" :key="cellIndex">
                        <LatexContent :content="cell" />
                      </td>
                    </tr>
                  </tbody>
                </table>
                <LatexContent v-else class="qa-text-block" :content="block.text" />
              </template>
            </div>
          </div>
          <div v-if="qaMessages.length === 0" class="qa-empty">上传文档后，可以在这里向知识库提问。</div>
        </div>
        <div v-if="qaCitations.length" class="qa-citations">
          <el-collapse>
            <el-collapse-item
              v-for="citation in qaCitations"
              :key="citation.chunkId"
              :title="`${citation.documentTitle || `文档 ${citation.documentId}`} / 切片 ${(citation.chunkIndex ?? 0) + 1}`"
            >
              <LatexContent class="qa-citation-text" :content="citation.text" />
            </el-collapse-item>
          </el-collapse>
        </div>
      </div>
      <div class="qa-input">
        <el-input v-model="qaQuestion" placeholder="输入问题" @keyup.enter="askQa" />
        <el-button type="primary" :loading="qaLoading" @click="askQa">发送</el-button>
      </div>
      <div class="qa-resize-edge top" @pointerdown.stop.prevent="startQaResize($event, 'top')"></div>
      <div class="qa-resize-edge right" @pointerdown.stop.prevent="startQaResize($event, 'right')"></div>
      <div class="qa-resize-edge bottom" @pointerdown.stop.prevent="startQaResize($event, 'bottom')"></div>
      <div class="qa-resize-edge left" @pointerdown.stop.prevent="startQaResize($event, 'left')"></div>
      <div class="qa-resize-corner top-left" @pointerdown.stop.prevent="startQaResize($event, 'top-left')"></div>
      <div class="qa-resize-corner top-right" @pointerdown.stop.prevent="startQaResize($event, 'top-right')"></div>
      <div class="qa-resize-corner bottom-right" @pointerdown.stop.prevent="startQaResize($event, 'bottom-right')"></div>
      <div class="qa-resize-corner bottom-left" @pointerdown.stop.prevent="startQaResize($event, 'bottom-left')"></div>
    </div>
    <div class="bookshelf" v-loading="loading">
      <div v-if="!docs.length && !loading" class="empty-state">还没有文档</div>
      <div v-else class="shelf-grid">
        <div v-for="item in shelfItems" :key="item.key" class="shelf-slot" :class="{ placeholder: item.placeholder }">
          <template v-if="!item.placeholder">
            <button class="book" @click="$router.push(`/documents/${item.doc.id}`)">
              <img v-if="iconFor(item.doc)" class="book-icon" :src="iconFor(item.doc)" alt="" />
              <div v-else class="book-placeholder">{{ extensionLabel(item.doc) }}</div>
              <span class="book-title" :title="item.doc.title">{{ item.doc.title }}</span>
            </button>
            <div class="book-actions">
              <el-button text size="small" @click="$router.push(`/documents/${item.doc.id}`)">编辑</el-button>
              <el-button text size="small" @click="reindex(item.doc.id)">索引</el-button>
              <el-button text size="small" type="danger" @click="remove(item.doc.id)">删除</el-button>
            </div>
          </template>
          <template v-else>
            <el-upload class="placeholder-upload" :show-file-list="false" :http-request="upload">
              <button class="book placeholder-book" type="button">
                <div class="empty-book-image"></div>
                <span class="book-title">上传文档</span>
              </button>
            </el-upload>
            <div class="book-actions placeholder-actions" aria-hidden="true">
              <span>占位</span>
            </div>
          </template>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { AUTH_TOKEN_KEY, http } from '../api/http'
import LatexContent from '../components/LatexContent.vue'

const docs = ref<any[]>([])
const loading = ref(false)
const syncingChunks = ref(false)
const columnsPerRow = 5
const qaOpen = ref(false)
const qaQuestion = ref('')
const qaSessionId = ref<number | null>(null)
const qaLoading = ref(false)
const qaMessages = ref<any[]>([])
const qaCitations = ref<any[]>([])
const qaUseKnowledgeBase = ref(true)
const qaHistoryOpen = ref(false)
const qaSessions = ref<any[]>([])
const qaPosition = ref({ x: 0, y: 0 })
const qaSize = ref({ width: 760, height: 520 })
const qaDragging = ref(false)
const qaResizing = ref(false)
let qaDragOffset = { x: 0, y: 0 }
let qaResizeStart = { x: 0, y: 0, width: 0, height: 0, positionX: 0, positionY: 0, direction: '' }

const qaCardStyle = computed(() => ({
  width: `${qaSize.value.width}px`,
  height: `${qaSize.value.height}px`,
  transform: `translate(${qaPosition.value.x}px, ${qaPosition.value.y}px)`
}))

const shelfItems = computed(() => {
  const realItems = docs.value.map((doc) => ({ key: `doc-${doc.id}`, doc, placeholder: false }))
  const remainder = realItems.length % columnsPerRow
  if (remainder !== 0) {
    realItems.push({ key: 'placeholder-tail', doc: null, placeholder: true })
  }
  return realItems
})

async function load() {
  loading.value = true
  const res: any = await http.get('/kb/documents')
  docs.value = res.data
  loading.value = false
}

async function upload(options: any) {
  const form = new FormData()
  form.append('file', options.file)
  try {
    await http.post('/kb/documents/upload', form)
    ElMessage.success('上传完成')
    load()
  } catch (error: any) {
    ElMessage.error(error?.message || '上传失败')
  }
}

async function reindex(id: number) {
  await http.post(`/kb/documents/${id}/reindex`)
  ElMessage.success('索引已更新')
  load()
}

async function syncOldChunks() {
  syncingChunks.value = true
  try {
    const res: any = await http.post('/kb/documents/sync-chunks')
    const data = res.data || {}
    ElMessage.success(`已同步 ${data.documentCount || 0} 个文档，生成 ${data.chunkCount || 0} 个切片`)
    load()
  } finally {
    syncingChunks.value = false
  }
}

async function remove(id: number) {
  await http.delete(`/kb/documents/${id}`)
  load()
}

function startQaDrag(event: PointerEvent) {
  const target = event.target as HTMLElement
  if (target.closest('button, .el-switch')) return
  qaDragging.value = true
  qaDragOffset = {
    x: event.clientX - qaPosition.value.x,
    y: event.clientY - qaPosition.value.y
  }
  window.addEventListener('pointermove', moveQaCard)
  window.addEventListener('pointerup', stopQaDrag)
}

function moveQaCard(event: PointerEvent) {
  if (!qaDragging.value) return
  const width = Math.min(qaSize.value.width, window.innerWidth - 32)
  const height = Math.min(qaSize.value.height, window.innerHeight - 32)
  const { left: baseLeft, top: baseTop } = qaBaseRect(width)
  qaPosition.value = {
    x: Math.min(Math.max(event.clientX - qaDragOffset.x, 16 - baseLeft), window.innerWidth - width - baseLeft - 16),
    y: Math.min(Math.max(event.clientY - qaDragOffset.y, 16 - baseTop), window.innerHeight - height - baseTop - 16)
  }
}

function stopQaDrag() {
  qaDragging.value = false
  window.removeEventListener('pointermove', moveQaCard)
  window.removeEventListener('pointerup', stopQaDrag)
}

function startQaResize(event: PointerEvent, direction: string) {
  qaResizing.value = true
  qaResizeStart = {
    x: event.clientX,
    y: event.clientY,
    width: qaSize.value.width,
    height: qaSize.value.height,
    positionX: qaPosition.value.x,
    positionY: qaPosition.value.y,
    direction
  }
  window.addEventListener('pointermove', resizeQaCard)
  window.addEventListener('pointerup', stopQaResize)
}

function resizeQaCard(event: PointerEvent) {
  if (!qaResizing.value) return
  const dx = event.clientX - qaResizeStart.x
  const dy = event.clientY - qaResizeStart.y
  const direction = qaResizeStart.direction
  const minWidth = 420
  const minHeight = 320
  const { left, top } = qaBaseRect(qaResizeStart.width)
  let absoluteLeft = left + qaResizeStart.positionX
  let absoluteTop = top + qaResizeStart.positionY
  let width = qaResizeStart.width
  let height = qaResizeStart.height

  if (isCornerResize(direction)) {
    const ratio = qaResizeStart.width / qaResizeStart.height
    const delta = cornerDelta(direction, dx, dy, ratio)
    width = qaResizeStart.width + delta
    height = width / ratio
    if (direction.includes('left')) absoluteLeft = left + qaResizeStart.positionX + qaResizeStart.width - width
    if (direction.includes('top')) absoluteTop = top + qaResizeStart.positionY + qaResizeStart.height - height
  } else {
    if (direction === 'right') width = qaResizeStart.width + dx
    if (direction === 'bottom') height = qaResizeStart.height + dy
    if (direction === 'left') {
      width = qaResizeStart.width - dx
      absoluteLeft = left + qaResizeStart.positionX + dx
    }
    if (direction === 'top') {
      height = qaResizeStart.height - dy
      absoluteTop = top + qaResizeStart.positionY + dy
    }
  }

  const constrained = constrainQaRect(absoluteLeft, absoluteTop, width, height, minWidth, minHeight)
  const currentBase = qaBaseRect(constrained.width)
  qaSize.value = { width: constrained.width, height: constrained.height }
  qaPosition.value = {
    x: constrained.left - currentBase.left,
    y: constrained.top - currentBase.top
  }
}

function qaBaseRect(width = qaSize.value.width) {
  return {
    left: window.innerWidth - Math.min(width, window.innerWidth - 32) - 36,
    top: 96
  }
}

function isCornerResize(direction: string) {
  return direction.includes('-')
}

function cornerDelta(direction: string, dx: number, dy: number, ratio: number) {
  const widthDelta = direction.includes('left') ? -dx : dx
  const heightDeltaAsWidth = (direction.includes('top') ? -dy : dy) * ratio
  return Math.abs(widthDelta) > Math.abs(heightDeltaAsWidth) ? widthDelta : heightDeltaAsWidth
}

function constrainQaRect(left: number, top: number, width: number, height: number, minWidth: number, minHeight: number) {
  width = Math.min(Math.max(minWidth, width), window.innerWidth - 32)
  height = Math.min(Math.max(minHeight, height), window.innerHeight - 32)
  left = Math.min(Math.max(16, left), window.innerWidth - width - 16)
  top = Math.min(Math.max(16, top), window.innerHeight - height - 16)
  return { left, top, width, height }
}

function stopQaResize() {
  qaResizing.value = false
  window.removeEventListener('pointermove', resizeQaCard)
  window.removeEventListener('pointerup', stopQaResize)
}

function newQaSession() {
  qaSessionId.value = null
  qaQuestion.value = ''
  qaMessages.value = []
  qaCitations.value = []
}

async function toggleQaHistory() {
  qaHistoryOpen.value = !qaHistoryOpen.value
  if (qaHistoryOpen.value) await loadQaSessions()
}

async function loadQaSessions() {
  const res: any = await http.get('/kb/chat/sessions')
  qaSessions.value = res.data || []
}

async function loadQaSession(id: number) {
  const res: any = await http.get(`/kb/chat/sessions/${id}`)
  qaSessionId.value = id
  const messages = res.data?.messages || []
  qaMessages.value = messages.map((message: any) => ({ role: message.role, content: message.content }))
  qaCitations.value = citationsForLatestAssistant(messages, res.data?.citations || [])
}

async function deleteQaSession(id: number) {
  await http.delete(`/kb/chat/sessions/${id}`)
  qaSessions.value = qaSessions.value.filter((session) => session.id !== id)
  if (qaSessionId.value === id) newQaSession()
  ElMessage.success('历史会话已删除')
}

async function askQa() {
  if (!qaQuestion.value.trim() || qaLoading.value) return
  const current = qaQuestion.value.trim()
  qaMessages.value.push({ role: 'user', content: current })
  const assistantIndex = qaMessages.value.push({ role: 'assistant', content: '' }) - 1
  qaQuestion.value = ''
  qaCitations.value = []
  qaLoading.value = true
  try {
    await streamChat({
      sessionId: qaSessionId.value,
      question: current,
      useKnowledgeBase: qaUseKnowledgeBase.value
    }, (token) => {
      qaMessages.value[assistantIndex].content += token
    }, (data) => {
      qaSessionId.value = data.sessionId
      qaMessages.value[assistantIndex].content = data.answer
      qaCitations.value = data.citations || []
      if (qaHistoryOpen.value) loadQaSessions()
    })
  } catch (error: any) {
    qaMessages.value.splice(assistantIndex, 1)
    ElMessage.error(error?.message || '问答失败')
  } finally {
    qaLoading.value = false
  }
}

async function streamChat(payload: any, onToken: (token: string) => void, onDone: (data: any) => void) {
  const token = localStorage.getItem(AUTH_TOKEN_KEY)
  const response = await fetch('/api/kb/chat/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    body: JSON.stringify(payload)
  })
  if (!response.ok || !response.body) throw new Error('问答失败')

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  while (true) {
    const { value, done } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const events = buffer.split(/\r?\n\r?\n/)
    buffer = events.pop() || ''
    for (const eventText of events) {
      handleStreamEvent(eventText, onToken, onDone)
    }
  }
  if (buffer.trim()) handleStreamEvent(buffer, onToken, onDone)
}

function handleStreamEvent(eventText: string, onToken: (token: string) => void, onDone: (data: any) => void) {
  const lines = eventText.split(/\r?\n/)
  const event = lines.find((line) => line.startsWith('event:'))?.slice(6).trim() || 'message'
  const data = lines
    .filter((line) => line.startsWith('data:'))
    .map((line) => line.slice(5).trimStart())
    .join('\n')
  if (event === 'token') onToken(data)
  if (event === 'done') onDone(JSON.parse(data))
  if (event === 'error') throw new Error(data)
}

function citationsForLatestAssistant(messages: any[], citations: any[]) {
  const latestAssistant = [...messages]
    .reverse()
    .find((message) => message.role === 'assistant' && message.citedChunkIds)
  if (!latestAssistant) return []
  const chunkIds = String(latestAssistant.citedChunkIds)
    .split(',')
    .map((id) => Number(id.trim()))
    .filter(Boolean)
  if (!chunkIds.length) return []
  const chunkIdSet = new Set(chunkIds)
  return citations.filter((citation) => chunkIdSet.has(Number(citation.chunkId)))
}

function messageBlocks(content = '') {
  if (!content) return [{ type: 'text', text: '' }]
  const lines = content.split('\n')
  const blocks: any[] = []
  const textBuffer: string[] = []
  let index = 0

  const flushText = () => {
    if (!textBuffer.length) return
    blocks.push({ type: 'text', text: textBuffer.join('\n') })
    textBuffer.length = 0
  }

  while (index < lines.length) {
    if (isMarkdownTableStart(lines, index)) {
      flushText()
      const tableLines = [lines[index], lines[index + 1]]
      index += 2
      while (index < lines.length && lines[index].includes('|') && lines[index].trim()) {
        tableLines.push(lines[index])
        index++
      }
      blocks.push(parseMarkdownTable(tableLines))
      continue
    }
    textBuffer.push(lines[index])
    index++
  }

  flushText()
  return blocks
}

function isMarkdownTableStart(lines: string[], index: number) {
  const header = lines[index] || ''
  const separator = lines[index + 1] || ''
  return header.includes('|') && /^\s*\|?\s*:?-{3,}:?\s*(\|\s*:?-{3,}:?\s*)+\|?\s*$/.test(separator)
}

function parseMarkdownTable(lines: string[]) {
  const headers = splitMarkdownRow(lines[0])
  const rows = lines.slice(2)
    .map(splitMarkdownRow)
    .filter((row) => row.some(Boolean))
    .map((row) => headers.map((_, index) => row[index] || ''))
  return { type: 'table', headers, rows }
}

function splitMarkdownRow(line: string) {
  return line
    .trim()
    .replace(/^\|/, '')
    .replace(/\|$/, '')
    .split('|')
    .map((cell) => cell.trim())
}

function iconFor(doc: any) {
  const ext = extension(doc.title)
  if (ext === 'pdf') return '/image/pdf.png'
  if (['doc', 'docx', 'word'].includes(ext)) return '/image/word.png'
  return ''
}

function extensionLabel(doc: any) {
  const ext = extension(doc.title)
  return ext ? ext.toUpperCase() : 'DOC'
}

function extension(title: string) {
  const index = title.lastIndexOf('.')
  if (index < 0) return ''
  return title.slice(index + 1).toLowerCase()
}

function formatShortTime(value: string) {
  if (!value) return '-'
  return new Date(value).toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}

onMounted(load)
onBeforeUnmount(() => {
  stopQaDrag()
  stopQaResize()
})
</script>

<style scoped>
.bookshelf {
  flex: 1 1 auto;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding-right: 8px;
}

.documents-page {
  height: calc(100vh - 116px);
  min-height: 0;
  padding-bottom: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.documents-page > .toolbar {
  flex: 0 0 auto;
  margin-bottom: 12px;
}

.qa-card {
  position: fixed;
  top: 96px;
  right: 36px;
  z-index: 20;
  min-width: 420px;
  min-height: 320px;
  max-width: calc(100vw - 32px);
  max-height: calc(100vh - 32px);
  padding: 16px;
  background: #fff;
  border: 1px solid #e8eaee;
  border-radius: 8px;
  box-shadow: 0 18px 44px rgba(24, 33, 47, .14);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  will-change: transform;
}

.qa-resize-edge,
.qa-resize-corner {
  position: absolute;
  z-index: 2;
  background: transparent;
  touch-action: none;
}

.qa-resize-edge.top {
  top: -4px;
  left: 12px;
  right: 12px;
  height: 8px;
  cursor: ns-resize;
}

.qa-resize-edge.right {
  top: 12px;
  right: -4px;
  bottom: 12px;
  width: 8px;
  cursor: ew-resize;
}

.qa-resize-edge.bottom {
  left: 12px;
  right: 12px;
  bottom: -4px;
  height: 8px;
  cursor: ns-resize;
}

.qa-resize-edge.left {
  top: 12px;
  left: -4px;
  bottom: 12px;
  width: 8px;
  cursor: ew-resize;
}

.qa-resize-corner {
  width: 14px;
  height: 14px;
}

.qa-resize-corner.top-left {
  top: -5px;
  left: -5px;
  cursor: nwse-resize;
}

.qa-resize-corner.top-right {
  top: -5px;
  right: -5px;
  cursor: nesw-resize;
}

.qa-resize-corner.bottom-right {
  right: -5px;
  bottom: -5px;
  cursor: nwse-resize;
}

.qa-resize-corner.bottom-left {
  left: -5px;
  bottom: -5px;
  cursor: nesw-resize;
}

.qa-head {
  flex: 0 0 auto;
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-start;
  margin-bottom: 12px;
  cursor: move;
  user-select: none;
  touch-action: none;
}

.qa-actions {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 4px;
}

.qa-knowledge-toggle {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-right: 8px;
  color: #4b5563;
  font-size: 13px;
}

.qa-body {
  flex: 1 1 auto;
  min-height: 0;
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(220px, .55fr);
  gap: 12px;
}

.qa-body.history-open {
  grid-template-columns: 180px minmax(0, 1fr) minmax(220px, .55fr);
}

.qa-history {
  min-height: 0;
  overflow-y: auto;
  border: 1px solid #f0f2f5;
  border-radius: 6px;
  background: #fbfcfd;
  padding: 8px;
}

.qa-history-empty {
  color: #6b7280;
  font-size: 13px;
  text-align: center;
  padding: 24px 8px;
}

.qa-history-item {
  position: relative;
  width: 100%;
  border: 0;
  border-radius: 6px;
  background: transparent;
  padding: 9px 10px;
  text-align: left;
  cursor: pointer;
  color: #18212f;
  display: grid;
  gap: 4px;
}

.qa-history-item:hover,
.qa-history-item.active {
  background: #eef4ff;
}

.qa-history-item span {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 13px;
  font-weight: 600;
  padding-right: 18px;
}

.qa-history-item small {
  color: #6b7280;
  font-size: 12px;
}

.qa-history-delete {
  position: absolute;
  top: 4px;
  right: 6px;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  color: #9ca3af;
  display: grid;
  place-items: center;
  font-size: 16px;
  line-height: 1;
  padding: 0 !important;
}

.qa-history-delete:hover {
  color: #dc2626;
  background: #fee2e2;
}

.qa-messages,
.qa-citations {
  min-height: 0;
  overflow-y: auto;
  border: 1px solid #f0f2f5;
  border-radius: 6px;
  background: #fbfcfd;
}

.qa-messages {
  padding: 12px;
}

.qa-citations {
  padding: 0 10px;
}

.qa-message {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 5px;
  padding: 6px 0;
}

.qa-message.user {
  align-items: flex-end;
}

.qa-role {
  color: #6b7280;
  font-size: 12px;
  padding: 0 4px;
}

.qa-message.user .qa-role {
  color: #2563eb;
}

.qa-content {
  max-width: min(76%, 620px);
  padding: 10px 12px;
  border-radius: 8px;
  background: #fff;
  border: 1px solid #e8eaee;
  color: #18212f;
  box-shadow: 0 1px 2px rgba(24, 33, 47, .04);
  overflow-x: auto;
  overflow-y: hidden;
}

.qa-message.user .qa-content {
  background: #2563eb;
  border-color: #2563eb;
  color: #fff;
}

.qa-message.assistant .qa-content {
  background: #f3f6fa;
}

.qa-content,
.qa-citation-text {
  white-space: pre-wrap;
  line-height: 1.65;
}

.qa-text-block {
  white-space: pre-wrap;
}

.qa-table {
  width: 100%;
  max-width: 100%;
  table-layout: fixed;
  border-collapse: collapse;
  margin: 6px 0;
  overflow: hidden;
  border: 1px solid #d9e0ea;
  border-radius: 6px;
  font-size: 13px;
  white-space: normal;
}

.qa-table th,
.qa-table td {
  padding: 8px 10px;
  border-bottom: 1px solid #e6ebf2;
  border-right: 1px solid #e6ebf2;
  text-align: left;
  vertical-align: top;
  word-break: break-word;
}

.qa-table th:last-child,
.qa-table td:last-child {
  border-right: 0;
}

.qa-table tr:last-child td {
  border-bottom: 0;
}

.qa-table th {
  background: #eef3f9;
  color: #1f2937;
  font-weight: 600;
}

.qa-citation-text {
  color: #4b5563;
  font-size: 13px;
}

.qa-empty {
  height: 100%;
  display: grid;
  place-items: center;
  color: #6b7280;
  font-size: 13px;
  text-align: center;
  padding: 24px;
}

.qa-input {
  flex: 0 0 auto;
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 10px;
  margin-top: 12px;
}

.qa-history::-webkit-scrollbar,
.qa-messages::-webkit-scrollbar,
.qa-citations::-webkit-scrollbar {
  width: 6px;
}

.qa-history::-webkit-scrollbar-thumb,
.qa-messages::-webkit-scrollbar-thumb,
.qa-citations::-webkit-scrollbar-thumb {
  background: #d6dbe3;
  border-radius: 999px;
}

.bookshelf::-webkit-scrollbar {
  width: 6px;
}

.bookshelf::-webkit-scrollbar-thumb {
  background: #d6dbe3;
  border-radius: 999px;
}

.bookshelf::-webkit-scrollbar-track {
  background: transparent;
}

.shelf-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 0 18px;
}

.shelf-slot {
  position: relative;
  min-height: 238px;
  padding: 14px 8px 30px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-end;
}

.book {
  width: 100%;
  min-height: 172px;
  border: 0;
  background: transparent;
  padding: 0;
  cursor: pointer;
  display: grid;
  justify-items: center;
  gap: 8px;
  color: #18212f;
}

.book-icon,
.book-placeholder,
.empty-book-image {
  width: 92px;
  height: 118px;
  border-radius: 6px;
}

.book-icon {
  object-fit: contain;
}

.book-placeholder,
.empty-book-image {
  display: grid;
  place-items: center;
  background: #eef1f5;
  border: 1px solid #d9dee7;
  color: #8b95a5;
  font-weight: 700;
}

.placeholder-upload,
:deep(.placeholder-upload .el-upload) {
  width: 100%;
  display: block;
}

.placeholder-book {
  opacity: .78;
}

.placeholder-book:hover {
  opacity: 1;
}

.empty-book-image {
  background:
    linear-gradient(135deg, transparent 0 72%, rgba(255,255,255,.58) 72% 100%),
    #e5e9ef;
}

.placeholder-actions {
  visibility: hidden;
}

.book-title {
  width: 100%;
  font-weight: 650;
  font-size: 14px;
  line-height: 1.35;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.book-actions {
  margin-top: 10px;
  display: flex;
  justify-content: center;
  gap: 2px;
  opacity: .72;
}

.shelf-slot:hover .book-actions {
  opacity: 1;
}

@media (max-width: 980px) {
  .shelf-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .shelf-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .documents-page {
    height: auto;
    overflow: visible;
  }

  .qa-card {
    top: 84px;
    right: 16px;
    height: 70vh;
  }

  .qa-body {
    grid-template-columns: 1fr;
  }

  .qa-body.history-open {
    grid-template-columns: 1fr;
  }

  .qa-history {
    width: auto;
    max-height: 160px;
  }

  .bookshelf {
    max-height: 70vh;
  }
}
</style>
