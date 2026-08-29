import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import LoginPage from '../pages/LoginPage.vue'
import DashboardPage from '../pages/DashboardPage.vue'
import DocumentsPage from '../pages/DocumentsPage.vue'
import EditorPage from '../pages/EditorPage.vue'
import NotesPage from '../pages/NotesPage.vue'
import NoteEditorPage from '../pages/NoteEditorPage.vue'
import CommunityPage from '../pages/CommunityPage.vue'
import PostDetailPage from '../pages/PostDetailPage.vue'
import ProfilePage from '../pages/ProfilePage.vue'
import ChangePasswordPage from '../pages/ChangePasswordPage.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: LoginPage },
    { path: '/', component: DashboardPage, meta: { auth: true } },
    { path: '/documents', component: DocumentsPage, meta: { auth: true } },
    { path: '/documents/new', component: EditorPage, meta: { auth: true } },
    { path: '/documents/:id', component: EditorPage, meta: { auth: true } },
    { path: '/notes', component: NotesPage, meta: { auth: true } },
    { path: '/notes/new', component: NoteEditorPage, meta: { auth: true } },
    { path: '/notes/:id', component: NoteEditorPage, meta: { auth: true } },
    { path: '/community', component: CommunityPage },
    { path: '/community/:id', component: PostDetailPage },
    { path: '/profile', component: ProfilePage, meta: { auth: true } },
    { path: '/change-password', component: ChangePasswordPage, meta: { auth: true } }
  ]
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.auth && !auth.token) return '/login'
})

export default router
