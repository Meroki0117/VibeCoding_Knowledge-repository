import axios from 'axios'

export const http = axios.create({ baseURL: '/api' })
export const AUTH_TOKEN_KEY = 'knowledge_community_mvp_token'

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(AUTH_TOKEN_KEY)
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  (response) => response.data,
  (error) => {
    if (error.response?.status === 401 || error.response?.status === 403) {
      localStorage.removeItem(AUTH_TOKEN_KEY)
    }
    return Promise.reject(error.response?.data ?? error)
  }
)
