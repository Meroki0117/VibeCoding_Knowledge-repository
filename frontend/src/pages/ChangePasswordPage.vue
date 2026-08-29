<template>
  <div class="page">
    <div class="toolbar">
      <div>
        <h1>更改密码</h1>
        <p class="muted">验证原密码后设置新的登录密码。</p>
      </div>
      <el-button text @click="$router.push('/profile')">返回个人中心</el-button>
    </div>

    <div class="panel password-panel">
      <el-form label-position="top">
        <el-form-item label="原密码">
          <el-input v-model="oldPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="newPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="确认新密码">
          <el-input v-model="confirmPassword" type="password" show-password />
        </el-form-item>
        <el-button type="primary" :loading="loading" @click="savePassword">保存新密码</el-button>
      </el-form>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { http } from '../api/http'

const router = useRouter()
const oldPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const loading = ref(false)

async function savePassword() {
  if (newPassword.value !== confirmPassword.value) {
    ElMessage.error('两次输入的新密码不一致')
    return
  }
  loading.value = true
  try {
    await http.put('/users/me/password', {
      oldPassword: oldPassword.value,
      newPassword: newPassword.value
    })
    ElMessage.success('密码已更新，请使用新密码登录')
    router.push('/profile')
  } catch (error: any) {
    ElMessage.error(error.message || '密码更新失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.password-panel {
  max-width: 480px;
}
</style>
