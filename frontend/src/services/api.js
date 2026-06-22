import axios from 'axios'
import { useAuthStore } from '../stores/auth'

const api = axios.create({
  baseURL: '/api',
  headers: {
    'Content-Type': 'application/json'
  }
})

let isRefreshing = false
let failedQueue = []

const processQueue = (error, token = null) => {
  failedQueue.forEach(prom => {
    if (error) {
      prom.reject(error)
    } else {
      prom.resolve(token)
    }
  })
  failedQueue = []
}

// Request interceptor - add Bearer token
api.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('token')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => {
    return Promise.reject(error)
  }
)

// Response interceptor - handle 401 and token refresh
api.interceptors.response.use(
  (response) => response,
  (error) => {
    const originalRequest = error.config

    if (error.response?.status === 401 && !originalRequest._retry) {
      if (isRefreshing) {
        return new Promise((resolve, reject) => {
          failedQueue.push({ resolve, reject })
        })
          .then(token => {
            originalRequest.headers.Authorization = `Bearer ${token}`
            return api(originalRequest)
          })
          .catch(err => Promise.reject(err))
      }

      originalRequest._retry = true
      isRefreshing = true

      const token = localStorage.getItem('token')
      if (token) {
        return api
          .post('/auth/refresh-token', { token })
          .then(response => {
            const newToken = response.data.data.token
            localStorage.setItem('token', newToken)

            const authStore = useAuthStore()
            authStore.token = newToken

            originalRequest.headers.Authorization = `Bearer ${newToken}`
            processQueue(null, newToken)
            return api(originalRequest)
          })
          .catch(err => {
            // Refresh failed, clear auth and redirect
            localStorage.removeItem('token')
            localStorage.removeItem('user')
            const authStore = useAuthStore()
            authStore.token = null
            authStore.user = null
            processQueue(err, null)

            if (window.location.pathname !== '/login') {
              window.location.href = '/login'
            }
            return Promise.reject(err)
          })
          .finally(() => {
            isRefreshing = false
          })
      } else {
        // No token to refresh, clear auth and redirect
        localStorage.removeItem('token')
        localStorage.removeItem('user')
        const authStore = useAuthStore()
        authStore.token = null
        authStore.user = null

        if (window.location.pathname !== '/login') {
          window.location.href = '/login'
        }
        return Promise.reject(error)
      }
    }

    return Promise.reject(error)
  }
)

export default api
