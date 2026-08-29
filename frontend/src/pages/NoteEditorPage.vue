<template>
  <div class="page note-editor-page">
    <div class="toolbar">
      <div>
        <h1>{{ isNew ? '编写笔记' : '编辑笔记' }}</h1>
        <p class="muted">调整字号和颜色后保存，笔记会展示在书架中。</p>
      </div>
      <div class="actions">
        <el-button @click="$router.push('/notes')">返回</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </div>
    </div>

    <div class="panel note-editor-shell" v-loading="loading">
      <el-input v-model="title" placeholder="笔记标题" size="large" />
      <div
        ref="editorRef"
        class="note-text"
        contenteditable="true"
        data-placeholder="开始编写笔记"
        @input="syncContent"
        @mouseup="showSelectionMenu"
        @keyup="showSelectionMenu"
      ></div>
      <div
        v-if="selectionMenu.visible"
        class="selection-menu"
        :style="{ left: `${selectionMenu.x}px`, top: `${selectionMenu.y}px` }"
        @mousedown.prevent
      >
        <button class="tool-button bold" title="加粗" @mousedown.prevent="applyBold">B</button>
        <button
          v-for="size in fontSizes"
          :key="size"
          class="tool-button"
          @mousedown.prevent="applyFontSize(size)"
        >
          {{ size }}
        </button>
        <button
          v-for="item in colorOptions"
          :key="item.value"
          class="color-button"
          :title="item.label"
          :style="{ background: item.value }"
          @mousedown.prevent="applyColor(item.value)"
        ></button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { http } from '../api/http'

const route = useRoute()
const router = useRouter()
const isNew = computed(() => route.params.id === undefined)
const title = ref('')
const content = ref('')
const fontSize = ref(16)
const color = ref('#18212f')
const loading = ref(false)
const saving = ref(false)
const editorRef = ref<HTMLDivElement | null>(null)
const savedRange = ref<Range | null>(null)
const selectionMenu = ref({ visible: false, x: 0, y: 0 })
const fontSizes = [14, 16, 18, 22, 26]
const colorOptions = [
  { label: '红色', value: '#dc2626' },
  { label: '黑色', value: '#18212f' },
  { label: '蓝色', value: '#2563eb' }
]

onMounted(load)
onMounted(() => document.addEventListener('mousedown', handleOutsideMouseDown))
onBeforeUnmount(() => document.removeEventListener('mousedown', handleOutsideMouseDown))

async function load() {
  if (isNew.value) return
  loading.value = true
  try {
    const res: any = await http.get(`/notes/${route.params.id}`)
    title.value = res.data.title
    content.value = res.data.content || ''
    fontSize.value = res.data.fontSize || 16
    color.value = res.data.color || '#18212f'
    await nextTick()
    setEditorContent(content.value)
  } finally {
    loading.value = false
  }
}

async function save() {
  saving.value = true
  try {
    const payload = {
      title: title.value.trim() || '未命名笔记',
      content: editorRef.value?.innerHTML || content.value,
      fontSize: fontSize.value,
      color: color.value
    }
    if (isNew.value) {
      await http.post('/notes', payload)
    } else {
      await http.put(`/notes/${route.params.id}`, payload)
    }
    ElMessage.success('笔记已保存')
    router.push('/notes')
  } finally {
    saving.value = false
  }
}

function syncContent() {
  content.value = editorRef.value?.innerHTML || ''
}

function setEditorContent(value: string) {
  if (!editorRef.value) return
  editorRef.value.innerHTML = value || ''
  syncContent()
}

function showSelectionMenu() {
  const editor = editorRef.value
  const selection = window.getSelection()
  if (!editor || !selection || selection.rangeCount === 0 || selection.isCollapsed) {
    selectionMenu.value.visible = false
    return
  }
  const range = selection.getRangeAt(0)
  if (!editor.contains(range.commonAncestorContainer)) {
    selectionMenu.value.visible = false
    return
  }
  savedRange.value = range.cloneRange()
  const rect = range.getBoundingClientRect()
  const editorRect = editor.getBoundingClientRect()
  selectionMenu.value = {
    visible: true,
    x: Math.min(Math.max(rect.left, editorRect.left), window.innerWidth - 280),
    y: Math.max(12, rect.top - 46)
  }
}

function applyFontSize(size: number) {
  fontSize.value = size
  applyToSelection(`font-size: ${size}px;`)
}

function applyColor(value: string) {
  color.value = value
  applyToSelection(`color: ${value};`)
}

function applyBold() {
  applyToSelection('font-weight: 700;')
}

function restoreSelection() {
  const editor = editorRef.value
  const selection = window.getSelection()
  if (!editor || !selection || !savedRange.value) return null
  selection.removeAllRanges()
  selection.addRange(savedRange.value)
  return savedRange.value
}

function applyToSelection(style: string) {
  const editor = editorRef.value
  const selection = window.getSelection()
  const range = restoreSelection()
  if (!editor || !selection || !range || selection.isCollapsed) return
  if (!editor.contains(range.commonAncestorContainer)) return
  const span = document.createElement('span')
  span.setAttribute('style', style)
  try {
    range.surroundContents(span)
  } catch {
    const fragment = range.extractContents()
    span.appendChild(fragment)
    range.insertNode(span)
  }
  selection.removeAllRanges()
  const nextRange = document.createRange()
  nextRange.selectNodeContents(span)
  selection.addRange(nextRange)
  savedRange.value = nextRange.cloneRange()
  syncContent()
  showSelectionMenu()
}

function handleOutsideMouseDown(event: MouseEvent) {
  const target = event.target as HTMLElement
  if (target.closest('.selection-menu') || editorRef.value?.contains(target)) return
  selectionMenu.value.visible = false
}
</script>

<style scoped>
.note-editor-page {
  height: calc(100vh - 116px);
  min-height: 0;
  padding-bottom: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.note-editor-page > .toolbar {
  flex: 0 0 auto;
  margin-bottom: 12px;
}

.note-editor-shell {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
  overflow: hidden;
}

.selection-menu {
  position: fixed;
  z-index: 3000;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px;
  border: 1px solid #e8eaee;
  border-radius: 8px;
  background: #fff;
  box-shadow: 0 12px 32px rgba(24, 33, 47, .16);
}

.tool-button,
.color-button {
  border: 1px solid #e1e5eb;
  background: #fff;
  border-radius: 6px;
  cursor: pointer;
}

.tool-button {
  min-width: 30px;
  height: 28px;
  color: #18212f;
  font-size: 13px;
}

.tool-button.bold {
  font-weight: 800;
}

.tool-button:hover {
  background: #eef4ff;
  border-color: #bfdbfe;
}

.color-button {
  width: 24px;
  height: 24px;
}

.color-button:hover {
  outline: 2px solid #bfdbfe;
  outline-offset: 1px;
}

.note-text {
  flex: 1 1 auto;
  min-height: 0;
  overflow-y: auto;
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  padding: 12px;
  background: #fff;
  color: #18212f;
  outline: none;
  line-height: 1.75;
  font-family: "Microsoft YaHei", system-ui, sans-serif;
  font-size: 16px;
  white-space: pre-wrap;
}

.note-text:focus {
  border-color: #409eff;
}

.note-text:empty::before {
  content: attr(data-placeholder);
  color: #a8abb2;
}

@media (max-width: 760px) {
  .note-editor-page {
    height: auto;
    overflow: visible;
  }

  .note-text {
    min-height: 520px;
  }
}
</style>
