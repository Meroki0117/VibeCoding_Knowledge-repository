<template>
  <div class="page dashboard-page">
    <div class="toolbar">
      <div>
        <h1>首页</h1>
        <p class="muted">查看近期上传情况与系统运行概览。</p>
      </div>
    </div>

    <div class="overview-grid">
      <div class="panel">
        <div class="panel-head">
          <div>
            <h3>近七天上传</h3>
            <p class="muted">按上传日期统计文件数量</p>
          </div>
          <span class="stat-number">{{ totalUploads }}</span>
        </div>
        <div class="bar-chart">
          <div v-for="item in dailyUploads" :key="item.date" class="bar-item">
            <div class="bar-track">
              <div class="bar-fill" :style="{ height: barHeight(item.count) }"></div>
            </div>
            <div class="bar-label">{{ shortDate(item.date) }}</div>
            <div class="bar-count">{{ item.count }}</div>
          </div>
        </div>
      </div>

      <div class="panel">
        <div class="panel-head">
          <div>
            <h3>知识库容量</h3>
            <p class="muted">当前账户文档、文本和切片占用</p>
          </div>
        </div>
        <div class="capacity-card">
          <div class="capacity-pie" :style="{ background: capacityPieBackground }">
            <div class="capacity-pie-inner">
              <div class="capacity-value">{{ knowledgeBaseCapacity.usedHuman }}</div>
              <div class="muted">已使用</div>
            </div>
          </div>
          <div class="legend">
            <div class="legend-item">
              <span class="legend-dot used"></span>
              <span>已使用</span>
              <strong>{{ knowledgeBaseCapacity.usedHuman }}</strong>
            </div>
            <div class="legend-item">
              <span class="legend-dot free"></span>
              <span>剩余容量</span>
              <strong>{{ knowledgeBaseCapacity.remainingHuman }}</strong>
            </div>
            <div class="legend-item">
              <span class="legend-dot docs"></span>
              <span>文档 / 切片</span>
              <strong>{{ knowledgeBaseCapacity.documentCount }} / {{ knowledgeBaseCapacity.chunkCount }}</strong>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="panel section">
      <div class="panel-head">
        <div>
          <h3>上传时间轴</h3>
          <p class="muted">展示最近七天内上传的文件</p>
        </div>
        <el-button text type="primary" @click="$router.push('/documents')">管理文档</el-button>
      </div>
      <div v-if="!timeline.length" class="empty-state">近七天还没有上传文件</div>
      <div v-else class="timeline-scroll">
        <div class="timeline">
          <div v-for="item in timeline" :key="item.documentId" class="timeline-item">
            <div class="timeline-dot"></div>
            <div>
              <div class="timeline-title">{{ item.fileName }}</div>
              <div class="muted">{{ formatDateTime(item.uploadedAt) }}</div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http } from '../api/http'

interface DailyUpload {
  date: string
  count: number
}

interface KnowledgeBaseCapacity {
  usedBytes: number
  capacityBytes: number
  remainingBytes: number
  usedHuman: string
  capacityHuman: string
  remainingHuman: string
  documentCount: number
  chunkCount: number
  fileBytes: number
  textBytes: number
  chunkBytes: number
}

interface TimelineItem {
  documentId: number
  fileName: string
  uploadedAt: string
}

const dailyUploads = ref<DailyUpload[]>([])
const knowledgeBaseCapacity = ref<KnowledgeBaseCapacity>({
  usedBytes: 0,
  capacityBytes: 1,
  remainingBytes: 1,
  usedHuman: '0 B',
  capacityHuman: '0 B',
  remainingHuman: '0 B',
  documentCount: 0,
  chunkCount: 0,
  fileBytes: 0,
  textBytes: 0,
  chunkBytes: 0
})
const timeline = ref<TimelineItem[]>([])

const totalUploads = computed(() => dailyUploads.value.reduce((sum, item) => sum + item.count, 0))
const maxUploads = computed(() => Math.max(1, ...dailyUploads.value.map((item) => item.count)))
const capacityUsedPercent = computed(() => {
  const capacity = Math.max(1, knowledgeBaseCapacity.value.capacityBytes)
  return Math.min(100, Math.max(1, (knowledgeBaseCapacity.value.usedBytes / capacity) * 100))
})
const capacityPieBackground = computed(() => {
  return `conic-gradient(#2563eb 0 ${capacityUsedPercent.value}%, #e8eaee ${capacityUsedPercent.value}% 100%)`
})

function barHeight(count: number) {
  return `${Math.max(6, (count / maxUploads.value) * 100)}%`
}

function shortDate(date: string) {
  return date.slice(5).replace('-', '/')
}

function formatDateTime(value: string) {
  return new Date(value).toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}

async function loadDashboard() {
  const res: any = await http.get('/dashboard')
  dailyUploads.value = res.data.dailyUploads
  knowledgeBaseCapacity.value = res.data.knowledgeBaseCapacity
  timeline.value = res.data.uploadTimeline
}

onMounted(loadDashboard)
</script>

<style scoped>
.dashboard-page {
  height: calc(100vh - 116px);
  min-height: 0;
  padding-bottom: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.dashboard-page > .toolbar {
  flex: 0 0 auto;
  margin-bottom: 12px;
}

.dashboard-page > .section {
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.dashboard-page > .section .panel-head {
  flex: 0 0 auto;
}

.overview-grid {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(260px, 1fr);
  gap: 14px;
  flex: 0 0 300px;
  min-height: 0;
}

.panel-head {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-start;
  margin-bottom: 14px;
}

.stat-number {
  font-size: 28px;
  font-weight: 700;
  color: #2563eb;
}

.bar-chart {
  height: 172px;
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 12px;
  align-items: end;
}

.bar-item {
  min-width: 0;
  display: grid;
  grid-template-rows: 1fr auto auto;
  gap: 8px;
  height: 100%;
  text-align: center;
}

.bar-track {
  position: relative;
  height: 100%;
  background: #f2f4f7;
  border-radius: 6px;
  overflow: hidden;
}

.bar-fill {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  background: #2563eb;
  border-radius: 6px 6px 0 0;
}

.bar-label,
.bar-count {
  color: #6b7280;
  font-size: 12px;
}

.capacity-card {
  min-height: 172px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.capacity-pie {
  width: 132px;
  height: 132px;
  border-radius: 50%;
  display: grid;
  place-items: center;
}

.capacity-pie-inner {
  width: 92px;
  height: 92px;
  border-radius: 50%;
  background: #fff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
}

.capacity-value {
  font-size: 18px;
  font-weight: 700;
  margin-bottom: 4px;
}

.legend {
  width: 100%;
  margin-top: 12px;
  display: grid;
  gap: 8px;
}

.legend-item {
  display: grid;
  grid-template-columns: auto 1fr auto;
  align-items: center;
  gap: 8px;
  color: #4b5563;
  font-size: 13px;
}

.legend-item strong {
  color: #18212f;
  font-weight: 600;
}

.legend-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
}

.legend-dot.used { background: #2563eb; }
.legend-dot.free { background: #e8eaee; }
.legend-dot.docs { background: #8b9bb4; }

.timeline-scroll {
  flex: 1 1 auto;
  max-height: none;
  min-height: 0;
  overflow-y: auto;
  padding-right: 8px;
}

.timeline-scroll::-webkit-scrollbar {
  width: 6px;
}

.timeline-scroll::-webkit-scrollbar-thumb {
  background: #d6dbe3;
  border-radius: 999px;
}

.timeline-scroll::-webkit-scrollbar-track {
  background: transparent;
}

.timeline {
  position: relative;
  padding-left: 8px;
}

.timeline-item {
  position: relative;
  display: grid;
  grid-template-columns: 18px 1fr;
  gap: 10px;
  padding: 0 0 18px;
}

.timeline-item:not(:last-child)::before {
  content: "";
  position: absolute;
  left: 5px;
  top: 14px;
  bottom: 0;
  width: 1px;
  background: #e8eaee;
}

.timeline-dot {
  width: 11px;
  height: 11px;
  border-radius: 50%;
  background: #2563eb;
  margin-top: 5px;
}

.timeline-title {
  font-weight: 600;
  margin-bottom: 4px;
}

@media (max-width: 900px) {
  .dashboard-page {
    height: auto;
    overflow: visible;
  }

  .overview-grid {
    grid-template-columns: 1fr;
    flex-basis: auto;
  }

  .timeline-scroll {
    max-height: 272px;
  }
}
</style>
