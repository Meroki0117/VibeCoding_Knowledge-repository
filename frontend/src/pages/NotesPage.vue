<template>
  <div class="page notes-page">
    <div class="toolbar">
      <div>
        <h1>我的笔记</h1>
        <p class="muted">记录想法、摘要和临时灵感。</p>
      </div>
      <el-button type="primary" @click="$router.push('/notes/new')">编写笔记</el-button>
    </div>

    <div class="noteshelf" v-loading="loading">
      <div v-if="!notes.length && !loading" class="empty-state">暂时未编写笔记哦</div>
      <div v-else class="shelf-grid">
        <div v-for="note in notes" :key="note.id" class="shelf-slot">
          <button class="note-book" @click="$router.push(`/notes/${note.id}`)">
            <div class="note-cover" :style="{ color: note.color }">
              <span class="note-lines"></span>
            </div>
            <span class="note-title" :title="note.title">{{ note.title }}</span>
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { http } from '../api/http'

const notes = ref<any[]>([])
const loading = ref(false)

onMounted(load)

async function load() {
  loading.value = true
  try {
    const res: any = await http.get('/notes')
    notes.value = res.data || []
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.notes-page {
  height: calc(100vh - 116px);
  min-height: 0;
  padding-bottom: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.notes-page > .toolbar {
  flex: 0 0 auto;
  margin-bottom: 12px;
}

.noteshelf {
  flex: 1 1 auto;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding-right: 8px;
}

.noteshelf::-webkit-scrollbar {
  width: 6px;
}

.noteshelf::-webkit-scrollbar-thumb {
  background: #d6dbe3;
  border-radius: 999px;
}

.shelf-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 0 18px;
}

.shelf-slot {
  min-height: 220px;
  padding: 14px 8px 30px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-end;
}

.note-book {
  width: 100%;
  min-height: 172px;
  border: 0;
  background: transparent;
  padding: 0;
  cursor: pointer;
  display: grid;
  justify-items: center;
  gap: 10px;
  color: #18212f;
}

.note-cover {
  width: 92px;
  height: 118px;
  border-radius: 6px;
  background: #fff8dc;
  border: 1px solid #e5d899;
  display: grid;
  place-items: center;
  box-shadow: inset 8px 0 0 rgba(37, 99, 235, .12);
}

.note-lines {
  width: 54px;
  height: 42px;
  background:
    linear-gradient(currentColor, currentColor) 0 0 / 54px 2px no-repeat,
    linear-gradient(currentColor, currentColor) 0 14px / 46px 2px no-repeat,
    linear-gradient(currentColor, currentColor) 0 28px / 50px 2px no-repeat;
  opacity: .55;
}

.note-title {
  width: 100%;
  font-weight: 650;
  font-size: 14px;
  line-height: 1.35;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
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
</style>
