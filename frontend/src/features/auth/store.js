import { defineStore } from 'pinia'
import { authService } from '@/features/auth/api.js'
import { configureSessionHooks, coordinator } from '@/shared/api/http.js'
import { accessToken } from '@/shared/api/session.js'
import { applyLocale, t } from '@/shared/i18n/index.js'
import { resetAllStores } from '@/shared/composables/useSessionReset.js'
import { errorMessage } from '@/shared/api/errors.js'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    user: null,
    loading: false,
    error: null,
    hydrated: false,
  }),

  getters: {
    // The token itself is memory-only (services/session.js); the store just exposes it reactively.
    token: () => accessToken.value,
    isAuthenticated: (state) => !!accessToken.value && !!state.user,
    isAdmin: (state) => state.user?.role === 'ADMIN',
    isModerator: (state) => state.user?.role === 'MODERATOR',
    /** Disabled accounts stay signed in but are read-only. */
    isDisabled: (state) => state.user?.enabled === false,
    isStaff: (state) => state.user?.role === 'ADMIN' || state.user?.role === 'MODERATOR',
    currentUser: (state) => state.user,
  },

  actions: {
    /** On startup / reload: trade the HttpOnly refresh cookie for an access token (401 = not signed in). */
    async hydrate() {
      if (this.hydrated) return
      try {
        await coordinator.refresh()
      } catch {
        this.clearSession()
      } finally {
        this.hydrated = true
      }
    },

    applySession({ token, user }) {
      accessToken.value = token
      this.setUser(user)
      this.hydrated = true
    },

    /** The one place the signed-in user changes: also adopts their saved language (see i18n). */
    setUser(user) {
      this.user = user
      if (user?.preferredLanguage) applyLocale(user.preferredLanguage)
    },

    /** Drop the session AND every other store's per-user data (bug #14: data leaking across users). */
    clearSession() {
      accessToken.value = null
      this.user = null
      resetAllStores({ except: [this.$id] })
    },

    async login(credentials) {
      this.loading = true
      this.error = null
      try {
        const response = await authService.login(credentials)
        this.applySession(response.data.data)
        return response.data
      } catch (error) {
        this.error = errorMessage(error, t('authPages.login.failed'))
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
        this.error = errorMessage(error, t('authPages.register.failed'))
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
        this.clearSession()
        this.hydrated = true
        coordinator.announceLogout()
      }
    },

    async fetchCurrentUser() {
      if (!accessToken.value) return

      const response = await authService.getCurrentUser()
      this.setUser(response.data.data.user)
    },

    async updateProfile(profileData) {
      this.loading = true
      this.error = null
      try {
        const response = await authService.updateProfile(profileData)
        this.setUser(response.data.data.user)
        return response.data
      } catch (error) {
        this.error = errorMessage(error, t('authPages.profile.updateFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },
    async disableAccount() {
      const response = await authService.disableAccount()
      this.setUser(response.data.data)
    },

    async enableAccount() {
      const response = await authService.enableAccount()
      this.setUser(response.data.data)
    },

    async requestEnable() {
      const response = await authService.requestEnable()
      this.setUser(response.data.data)
    },

    // Stateless flows: errors propagate so the page can show field-level feedback.
    async verifyEmail(token) {
      return (await authService.verifyEmail(token)).data
    },

    async resendVerification(email) {
      return (await authService.resendVerification(email)).data
    },

    async forgotPassword(email) {
      return (await authService.forgotPassword(email)).data
    },

    async resetPassword(payload) {
      return (await authService.resetPassword(payload)).data
    },

    async changePassword(payload) {
      return (await authService.changePassword(payload)).data
    },

    async isGoogleEnabled() {
      const response = await authService.getPublicConfig()
      return Boolean(response.data.data.googleEnabled)
    },
  },
})

/** Wire the HTTP layer to the store once Pinia exists (called from main.js). */
export function bindSessionHooks(router) {
  const store = useAuthStore()
  configureSessionHooks({
    refreshed: ({ user }) => {
      store.setUser(user)
    },
    lost: () => {
      store.clearSession()
      if (router.currentRoute.value.meta.requiresAuth) {
        router.push({ path: '/login', query: { redirect: router.currentRoute.value.fullPath } })
      }
    },
  })
}
