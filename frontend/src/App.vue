<template>
  <el-container class="shell">
    <el-aside v-if="showAppShell" width="216px" class="side">
      <div class="brand">Knowledge MVP</div>
        <el-menu router :default-active="$route.path">
        <el-menu-item index="/">首页</el-menu-item>
        <el-menu-item index="/documents">我的知识库</el-menu-item>
        <el-menu-item index="/notes">我的笔记</el-menu-item>
        <el-menu-item index="/community">内容社区</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header v-if="showAppShell" class="topbar">
        <el-dropdown trigger="hover" @command="handleUserCommand">
          <div class="user-trigger">
            <img v-if="auth.user?.avatarUrl" class="header-avatar" :src="auth.user.avatarUrl" alt="avatar" />
            <div v-else class="header-avatar default-avatar">{{ avatarText }}</div>
            <span>{{ auth.user?.displayName || '用户' }}</span>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="profile">个人中心</el-dropdown-item>
              <el-dropdown-item command="logout" class="logout-menu-item">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>
      <el-main>
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from './stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const showAppShell = computed(() => auth.token && route.path !== '/login')
const avatarText = computed(() => (auth.user?.displayName || '用').slice(0, 1).toUpperCase())

onMounted(() => auth.loadMe())

function logout() {
  auth.logout()
  router.push('/login')
}

function handleUserCommand(command: string) {
  if (command === 'profile') router.push('/profile')
  if (command === 'logout') logout()
}
</script>

<style scoped>
.user-trigger {
  display: flex;
  align-items: center;
  gap: 9px;
  cursor: pointer;
  color: #374151;
  outline: none;
}

.header-avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  object-fit: cover;
}

.default-avatar {
  display: grid;
  place-items: center;
  background: #eef4ff;
  color: #2563eb;
  font-weight: 700;
  font-size: 13px;
}

:deep(.logout-menu-item:hover) {
  color: #dc2626 !important;
}
</style>
