import axios from 'axios'
import { currentLocale } from '@/shared/i18n/index.js'
import { accessToken } from '@/shared/api/session.js'
import { createRefreshCoordinator } from '@/shared/api/refreshCoordinator.js'

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api'

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: { 'Content-Type': 'application/json' },
})

// Endpoints where a 401 means "wrong credentials / no session", never "access token expired".
const NO_REFRESH_PATHS = [
  '/auth/login',
  '/auth/register',
  '/auth/forgot-password',
  '/auth/reset-password',
  '/auth/refresh',
  '/auth/logout',
]

const skipsRefresh = (url = '') => NO_REFRESH_PATHS.some((path) => url.includes(path))

// withCredentials is false by default and the frontend is same-origin, so the cookie is sent automatically.
// The refresh call uses a bare axios call so it never goes through the interceptors below.
const requestRefresh = async () => {
  const response = await axios.post(`${API_BASE_URL}/auth/refresh`, null, {
    headers: { 'Accept-Language': currentLocale() },
  })
  return response.data.data
}

let onSessionRefreshed = () => {}
let onSessionLost = () => {}

export const coordinator = createRefreshCoordinator({
  refresh: async () => {
    const data = await requestRefresh()
    accessToken.value = data.token
    onSessionRefreshed(data)
    return data.token
  },
})

coordinator.onRemoteToken((token) => {
  accessToken.value = token
})
coordinator.onRemoteLogout(() => {
  accessToken.value = null
  onSessionLost()
})

/** The auth store plugs in here so this module does not depend on the store (no import cycle). */
export function configureSessionHooks({ refreshed, lost }) {
  onSessionRefreshed = refreshed || onSessionRefreshed
  onSessionLost = lost || onSessionLost
}

api.interceptors.request.use((config) => {
  if (accessToken.value && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${accessToken.value}`
  }
  config.headers['Accept-Language'] = currentLocale()
  return config
})

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config || {}
    const retriable =
      error.response?.status === 401 && !original._retried && !skipsRefresh(original.url)
    if (!retriable) {
      return Promise.reject(error)
    }

    try {
      const token = await coordinator.refresh()
      original._retried = true
      original.headers.Authorization = `Bearer ${token}`
      return api(original)
    } catch {
      accessToken.value = null
      onSessionLost()
      return Promise.reject(error)
    }
  }
)

export default api
