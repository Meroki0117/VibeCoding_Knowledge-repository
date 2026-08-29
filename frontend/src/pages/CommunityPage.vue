<template>
  <div class="page">
    <div class="toolbar">
      <div>
        <h1>内容社区</h1>
        <p class="muted">公开内容流，适合轻量分享与讨论。</p>
      </div>
      <el-button type="primary" @click="dialog = true">发布内容</el-button>
    </div>
    <div class="simple-list">
      <div v-if="!posts.length" class="empty-state">还没有公开内容</div>
      <div v-for="post in posts" :key="post.id" class="simple-row">
        <div class="row-main">
          <div>
            <h3>{{ post.title }}</h3>
            <p class="muted">点赞 {{ post.likes }}</p>
            <p class="content excerpt">{{ excerpt(post.content) }}</p>
          </div>
          <el-button text type="primary" @click="$router.push(`/community/${post.id}`)">查看</el-button>
        </div>
      </div>
    </div>
    <el-dialog v-model="dialog" title="发布内容" width="640px">
      <el-form label-position="top">
        <el-form-item label="标题"><el-input v-model="form.title" /></el-form-item>
        <el-form-item label="正文"><el-input v-model="form.content" type="textarea" :rows="10" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="publish">发布</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { http } from '../api/http'

const posts = ref<any[]>([])
const dialog = ref(false)
const form = reactive({ title: '', content: '' })

async function load() {
  const res: any = await http.get('/community/posts')
  posts.value = res.data
}

async function publish() {
  await http.post('/community/posts', { ...form, visibility: 'PUBLIC' })
  form.title = ''
  form.content = ''
  dialog.value = false
  ElMessage.success('已发布')
  load()
}

function excerpt(text: string) {
  return text.length > 120 ? `${text.slice(0, 120)}...` : text
}

onMounted(load)
</script>

<style scoped>
.excerpt { margin-bottom: 0; color: #374151; }
</style>
