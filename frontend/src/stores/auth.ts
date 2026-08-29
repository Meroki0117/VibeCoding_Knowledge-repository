import { defineStore } from 'pinia'
import { AUTH_TOKEN_KEY, http } from '../api/http'

export interface User {
  id: number
  email: string
  displayName: string
  role: string
  avatarUrl?: string
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(AUTH_TOKEN_KEY) || '',
    user: null as User | null
  }),
  actions: {
    async login(email: string, password: string) {
      const res: any = await http.post('/auth/login', { email, password })
      this.token = res.data.token
      this.user = res.data.user
      localStorage.setItem(AUTH_TOKEN_KEY, this.token)
    },
    async register(email: string, password: string, displayName: string) {
      const res: any = await http.post('/auth/register', { email, password, displayName })
      this.token = res.data.token
      this.user = res.data.user
      localStorage.setItem(AUTH_TOKEN_KEY, this.token)
    },
    async loadMe() {
      if (!this.token) return
      try {
        const res: any = await http.get('/users/me')
        this.user = res.data
      } catch {
        this.logout()
      }
    },
    setUser(user: User) {
      this.user = user
    },
    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem(AUTH_TOKEN_KEY)
    }
  }
})
