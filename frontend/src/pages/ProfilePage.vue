<template>
  <div class="page">
    <div class="toolbar">
      <div>
        <h1>个人中心</h1>
        <p class="muted">管理头像和用户名称。</p>
      </div>
    </div>

    <div class="profile-grid">
      <div class="panel avatar-panel">
        <img v-if="auth.user?.avatarUrl" class="profile-avatar" :src="auth.user.avatarUrl" alt="avatar" />
        <div v-else class="profile-avatar default-profile-avatar">{{ avatarText }}</div>
        <div>
          <h3>{{ auth.user?.displayName }}</h3>
          <p class="muted">{{ auth.user?.email }}</p>
        </div>
        <el-upload :show-file-list="false" :http-request="uploadAvatar" accept="image/*">
          <el-button :loading="avatarLoading">上传头像</el-button>
        </el-upload>
      </div>

      <div class="panel">
        <h3>基础信息</h3>
        <el-form label-position="top" class="profile-form">
          <el-form-item label="用户名称">
            <el-input v-model="displayName" placeholder="输入新的用户名称" />
          </el-form-item>
          <el-button type="primary" :loading="profileLoading" @click="saveProfile">保存名称</el-button>
        </el-form>
      </div>

      <div class="panel">
        <h3>账号安全</h3>
        <p class="muted security-copy">需要更新登录密码时，请前往单独页面完成验证。</p>
        <el-button @click="$router.push('/change-password')">忘记密码</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { http } from '../api/http'
import { useAuthStore, type User } from '../stores/auth'

const auth = useAuthStore()
const displayName = ref('')
const avatarLoading = ref(false)
const profileLoading = ref(false)

const avatarText = computed(() => (auth.user?.displayName || '用').slice(0, 1).toUpperCase())

onMounted(() => {
  displayName.value = auth.user?.displayName || ''
})

async function uploadAvatar(options: any) {
  avatarLoading.value = true
  try {
    const form = new FormData()
    form.append('file', options.file)
    const res: any = await http.post('/users/me/avatar', form)
    auth.setUser(res.data as User)
    ElMessage.success('头像已更新')
  } catch (error: any) {
    ElMessage.error(error.message || '头像上传失败')
  } finally {
    avatarLoading.value = false
  }
}

async function saveProfile() {
  profileLoading.value = true
  try {
    const res: any = await http.put('/users/me', { displayName: displayName.value })
    auth.setUser(res.data as User)
    ElMessage.success('用户名称已更新')
  } catch (error: any) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    profileLoading.value = false
  }
}

</script>

<style scoped>
.profile-grid {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 14px;
  align-items: start;
}

.avatar-panel {
  display: grid;
  justify-items: center;
  gap: 14px;
  text-align: center;
}

.profile-avatar {
  width: 92px;
  height: 92px;
  border-radius: 50%;
  object-fit: cover;
}

.default-profile-avatar {
  display: grid;
  place-items: center;
  background: #eef4ff;
  color: #2563eb;
  font-size: 34px;
  font-weight: 700;
}

.profile-form {
  max-width: 420px;
}

.security-copy {
  margin-bottom: 16px;
}

@media (max-width: 840px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }
}
</style>
