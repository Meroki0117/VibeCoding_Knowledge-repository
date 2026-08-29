<template>
  <div class="page document-editor-page">
    <div class="toolbar">
      <div>
        <h1>{{ isNew ? '新建文档' : '文档编辑' }}</h1>
        <p class="muted">直接修改文档内容，保存后会自动重新切片并覆盖原索引。</p>
      </div>
      <div class="actions">
        <el-button @click="previewMode = !previewMode">{{ previewMode ? '继续编辑' : '公式预览' }}</el-button>
        <el-button @click="backToDocuments">返回</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </div>
    </div>

    <div class="panel editor-shell" v-loading="loading">
      <div class="editor-meta">
        <el-input v-model="title" placeholder="文件名" size="large" />
        <el-tag v-if="fileTypeLabel" effect="plain">{{ fileTypeLabel }}</el-tag>
      </div>
      <div v-if="previewMode" class="editor-preview">
        <LatexContent :content="content" />
      </div>
      <el-input
        v-else
        v-model="content"
        type="textarea"
        resize="none"
        placeholder="在这里编辑文档内容"
        class="editor-text"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { http } from '../api/http'
import LatexContent from '../components/LatexContent.vue'

const route = useRoute()
const router = useRouter()
const isNew = computed(() => route.params.id === undefined)
const title = ref('')
const content = ref('')
const contentType = ref('')
const loading = ref(false)
const saving = ref(false)
const previewMode = ref(false)

const extension = computed(() => {
  const index = title.value.lastIndexOf('.')
  return index >= 0 ? title.value.slice(index + 1).toLowerCase() : ''
})
const fileTypeLabel = computed(() => extension.value ? extension.value.toUpperCase() : contentType.value)

onMounted(loadDocument)

async function loadDocument() {
  if (isNew.value) return
  loading.value = true
  try {
    const res: any = await http.get(`/kb/documents/${route.params.id}`)
    title.value = res.data.title
    content.value = res.data.content || ''
    contentType.value = res.data.contentType || ''
  } finally {
    loading.value = false
  }
}

async function save() {
  if (!title.value.trim()) {
    ElMessage.error('文件名不能为空')
    return
  }
  saving.value = true
  try {
    const payload = { title: title.value.trim(), content: content.value }
    if (isNew.value) {
      await http.post('/kb/documents', payload)
    } else {
      await http.put(`/kb/documents/${route.params.id}`, payload)
    }
    ElMessage.success('已保存并重新切片')
    backToDocuments()
  } finally {
    saving.value = false
  }
}

function backToDocuments() {
  router.push('/documents')
}
</script>

<style scoped>
.document-editor-page {
  height: calc(100vh - 116px);
  min-height: 0;
  padding-bottom: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.document-editor-page > .toolbar {
  flex: 0 0 auto;
  margin-bottom: 12px;
}

.editor-shell {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
  overflow: hidden;
}

.editor-meta {
  flex: 0 0 auto;
  display: grid;
  grid-template-columns: 1fr auto;
  align-items: center;
  gap: 10px;
}

:deep(.editor-text) {
  flex: 1 1 auto;
  min-height: 0;
}

:deep(.editor-text .el-textarea__inner) {
  height: 100%;
  min-height: 100%;
  line-height: 1.75;
  font-family: "Microsoft YaHei", system-ui, sans-serif;
  white-space: pre-wrap;
}

.editor-preview {
  flex: 1 1 auto;
  min-height: 0;
  overflow: auto;
  padding: 16px;
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  background: #fff;
  line-height: 1.75;
  color: #18212f;
}

@media (max-width: 900px) {
  .document-editor-page {
    height: auto;
    overflow: visible;
  }

  :deep(.editor-text .el-textarea__inner) {
    min-height: 520px;
  }
}
</style>
