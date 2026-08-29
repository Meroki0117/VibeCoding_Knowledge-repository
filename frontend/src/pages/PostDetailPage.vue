<template>
  <div class="page" v-if="detail">
    <div class="toolbar">
      <div>
        <h1>{{ detail.post.title }}</h1>
        <p class="muted">点赞 {{ detail.likes }}</p>
      </div>
      <el-button @click="like">点赞</el-button>
    </div>
    <div class="panel">
      <LatexContent class="content" :content="detail.post.content" />
    </div>
    <div class="panel section">
      <h3>评论</h3>
      <div v-if="!detail.comments.length" class="muted empty-comment">暂无评论</div>
      <div v-for="comment in detail.comments" :key="comment.id" class="comment">
        <LatexContent class="content comment-content" :content="comment.content" />
        <el-button v-if="auth.user?.id === comment.userId" link type="danger" @click="removeComment(comment.id)">删除</el-button>
      </div>
      <div class="askbar">
        <el-input v-model="content" placeholder="写评论" @keyup.enter="submitComment" />
        <el-button @click="submitComment">发送</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { http } from '../api/http'
import { useAuthStore } from '../stores/auth'
import LatexContent from '../components/LatexContent.vue'

const route = useRoute()
const auth = useAuthStore()
const detail = ref<any | null>(null)
const content = ref('')

async function load() {
  const res: any = await http.get(`/community/posts/${route.params.id}`)
  detail.value = res.data
}

async function like() {
  await http.post(`/community/posts/${route.params.id}/like`)
  ElMessage.success('已点赞')
  load()
}

async function submitComment() {
  if (!content.value.trim()) return
  await http.post(`/community/posts/${route.params.id}/comments`, { content: content.value })
  content.value = ''
  load()
}

async function removeComment(id: number) {
  await http.delete(`/community/comments/${id}`)
  load()
}

onMounted(load)
</script>

<style scoped>
.comment { display: flex; justify-content: space-between; gap: 12px; padding: 10px 0; border-bottom: 1px solid #edf0f3; }
.empty-comment { padding: 12px 0; }
.askbar { display: grid; grid-template-columns: 1fr auto; gap: 10px; margin-top: 14px; }
</style>
