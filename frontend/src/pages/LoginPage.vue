<template>
  <div class="auth-page">
    <div class="auth-box">
      <div class="auth-brand">知识库与内容社区 MVP</div>
      <p class="muted">管理私有文档，基于引用进行问答。</p>
      <h2>{{ mode === 'login' ? '登录' : '注册' }}</h2>
      <el-form label-position="top" @submit.prevent>
        <el-form-item v-if="mode === 'register'" label="昵称">
          <el-input v-model="displayName" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="email" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="password" type="password" show-password />
        </el-form-item>
        <el-button type="primary" :loading="loading" style="width: 100%" @click="submit">
          {{ mode === 'login' ? '登录' : '创建账号' }}
        </el-button>
      </el-form>
      <el-button link style="margin-top: 12px" @click="mode = mode === 'login' ? 'register' : 'login'">
        {{ mode === 'login' ? '没有账号？去注册' : '已有账号？去登录' }}
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const router = useRouter()
const mode = ref<'login' | 'register'>('login')
const email = ref('demo@example.com')
const password = ref('123456')
const displayName = ref('Demo User')
const loading = ref(false)

async function submit() {
  loading.value = true
  try {
    if (mode.value === 'login') await auth.login(email.value, password.value)
    else await auth.register(email.value, password.value, displayName.value)
    router.push('/')
  } catch (error: any) {
    ElMessage.error(error.message || '操作失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-brand {
  font-size: 21px;
  font-weight: 700;
  margin-bottom: 6px;
}
</style>
