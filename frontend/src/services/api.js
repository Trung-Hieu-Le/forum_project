import axios from 'axios'
import { useAuthStore } from '../stores/auth'

const api = axios.create({
  baseURL: '/api',
  headers: {
    'Content-Type': 'application/json'
  }
})

const AUTH_PUBLIC_PATHS = [
  '/auth/login',
  '/auth/register',
  '/auth/forgot-password',
  '/auth/reset-password',
  '/auth/refresh-token'
]

let isRefreshing = false
let failedQueue = []

const isAuthPublicRequest = (url = '') =>
  AUTH_PUBLIC_PATHS.some((path) => url.includes(path))

const processQueue = (error, token = null) => {
  failedQueue.forEach((prom) => {
    if (error) {
      prom.reject(error)
    } else {
      prom.resolve(token)
    }
  })
  failedQueue = []
}

const clearAuthAndRedirect = () => {
  localStorage.removeItem('token')
  localStorage.removeItem('user')
  const authStore = useAuthStore()
  authStore.token = null
  authStore.user = null

  if (window.location.pathname !== '/login') {
    window.location.href = '/login'
  }
}

api.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('token')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const originalRequest = error.config || {}
    const status = error.response?.status
    const requestUrl = originalRequest.url || ''

    const hadBearer = Boolean(originalRequest.headers?.Authorization)
    const shouldAttemptRefresh =
      status === 401 &&
      !originalRequest._retry &&
      hadBearer &&
      !isAuthPublicRequest(requestUrl)

    if (!shouldAttemptRefresh) {
      return Promise.reject(error)
    }

    if (isRefreshing) {
      return new Promise((resolve, reject) => {
        failedQueue.push({ resolve, reject })
      })
        .then((token) => {
          originalRequest.headers.Authorization = `Bearer ${token}`
          return api(originalRequest)
        })
        .catch((err) => Promise.reject(err))
    }

    originalRequest._retry = true
    isRefreshing = true

    const token = localStorage.getItem('token')
    if (!token) {
      isRefreshing = false
      clearAuthAndRedirect()
      return Promise.reject(error)
    }

    return api
      .post('/auth/refresh-token', { token })
      .then((response) => {
        const newToken = response.data.data.token
        localStorage.setItem('token', newToken)

        const authStore = useAuthStore()
        authStore.token = newToken

        originalRequest.headers.Authorization = `Bearer ${newToken}`
        processQueue(null, newToken)
        return api(originalRequest)
      })
      .catch((err) => {
        clearAuthAndRedirect()
        processQueue(err, null)
        return Promise.reject(err)
      })
      .finally(() => {
        isRefreshing = false
      })
  }
)

export default api
