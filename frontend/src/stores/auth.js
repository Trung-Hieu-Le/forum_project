import { defineStore } from 'pinia'
import { authService } from '../services/authService'

const parseStoredUser = () => {
  try {
    const stored = localStorage.getItem('user')
    if (!stored) return null
    const parsed = JSON.parse(stored)
    if (!parsed || typeof parsed !== 'object') return null
    return parsed
  } catch (error) {
    console.error('Failed to parse stored user:', error)
    localStorage.removeItem('user')
    return null
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    user: parseStoredUser(),
    token: localStorage.getItem('token') || null,
    loading: false,
    error: null,
    hydrated: false
  }),

  getters: {
    isAuthenticated: (state) => !!state.token && !!state.user,
    isAdmin: (state) => state.user?.role === 'ADMIN',
    currentUser: (state) => state.user
  },

  actions: {
    async hydrate() {
      if (this.hydrated) return
      if (!this.token) {
        this.hydrated = true
        return
      }
      try {
        await this.fetchCurrentUser()
      } catch (error) {
        const status = error.response?.status
        if (status === 401 || status === 403) {
          this.token = null
          this.user = null
          localStorage.removeItem('token')
          localStorage.removeItem('user')
        }
      } finally {
        this.hydrated = true
      }
    },

    async login(credentials) {
      this.loading = true
      this.error = null
      try {
        const response = await authService.login(credentials)
        const { token, user } = response.data.data

        this.token = token
        this.user = user
        this.hydrated = true

        localStorage.setItem('token', token)
        localStorage.setItem('user', JSON.stringify(user))

        return response.data
      } catch (error) {
        this.error = error.response?.data?.message || 'Login failed'
        throw error
      } finally {
        this.loading = false
      }
    },

    async register(userData) {
      this.loading = true
      this.error = null
      try {
        const response = await authService.register(userData)
        return response.data
      } catch (error) {
        this.error = error.response?.data?.message || 'Registration failed'
        throw error
      } finally {
        this.loading = false
      }
    },

    async logout() {
      try {
        await authService.logout()
      } catch (error) {
        console.error('Logout error:', error)
      } finally {
        this.token = null
        this.user = null
        this.hydrated = true
        localStorage.removeItem('token')
        localStorage.removeItem('user')
      }
    },

    async fetchCurrentUser() {
      if (!this.token) return

      const response = await authService.getCurrentUser()
      this.user = response.data.data.user
      localStorage.setItem('user', JSON.stringify(this.user))
    },

    async updateProfile(profileData) {
      this.loading = true
      this.error = null
      try {
        const response = await authService.updateProfile(profileData)
        this.user = response.data.data.user
        localStorage.setItem('user', JSON.stringify(this.user))
        return response.data
      } catch (error) {
        this.error = error.response?.data?.message || 'Profile update failed'
        throw error
      } finally {
        this.loading = false
      }
    }
  }
})
