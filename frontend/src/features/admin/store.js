import { defineStore } from 'pinia'
import { adminService } from '@/features/admin/api.js'
import { errorMessage } from '@/shared/api/errors.js'
import { t } from '@/shared/i18n/index.js'

export const useAdminStore = defineStore('admin', {
  state: () => ({
    stats: null,
    users: [],
    usersPage: { page: 0, totalPages: 0, totalElements: 0 },
    moderationThreads: [],
    moderationThreadsPage: { page: 0, totalPages: 0, totalElements: 0 },
    hiddenComments: [],
    hiddenCommentsPage: { page: 0, totalPages: 0, totalElements: 0 },
    moderationLogs: [],
    moderationLogsPage: { page: 0, totalPages: 0, totalElements: 0 },
    loading: false,
    error: null,
  }),

  actions: {
    async fetchDashboard() {
      this.loading = true
      this.error = null
      try {
        const response = await adminService.fetchDashboard()
        this.stats = response.data.data
        return this.stats
      } catch (error) {
        this.error = errorMessage(error, t('miscUi.stores.loadDashboardFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },

    async fetchUsers(page = 0, role = null, keyword = '') {
      this.loading = true
      this.error = null
      try {
        const response = await adminService.fetchUsers(page, undefined, role, keyword)
        const data = response.data.data
        this.users = data.content || []
        this.usersPage = {
          page: data.number ?? page,
          totalPages: data.totalPages ?? 0,
          totalElements: data.totalElements ?? 0,
        }
        return data
      } catch (error) {
        this.error = errorMessage(error, t('miscUi.stores.loadUsersFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },

    async fetchModerationThreads(page = 0, status = null, visibility = null) {
      this.loading = true
      this.error = null
      try {
        const response = await adminService.fetchModerationThreads(
          page,
          undefined,
          status,
          visibility
        )
        const data = response.data.data
        this.moderationThreads = data.content || []
        this.moderationThreadsPage = {
          page: data.number ?? page,
          totalPages: data.totalPages ?? 0,
          totalElements: data.totalElements ?? 0,
        }
        return data
      } catch (error) {
        this.error = errorMessage(error, t('miscUi.stores.loadThreadsFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },

    async fetchHiddenComments(page = 0) {
      this.loading = true
      this.error = null
      try {
        const response = await adminService.fetchHiddenComments(page)
        const data = response.data.data
        this.hiddenComments = data.content || []
        this.hiddenCommentsPage = {
          page: data.number ?? page,
          totalPages: data.totalPages ?? 0,
          totalElements: data.totalElements ?? 0,
        }
        return data
      } catch (error) {
        this.error = errorMessage(error, t('miscUi.stores.loadCommentsFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },

    async fetchModerationLogs(page = 0) {
      this.loading = true
      this.error = null
      try {
        const response = await adminService.fetchModerationLogs(page)
        const data = response.data.data
        this.moderationLogs = data.content || []
        this.moderationLogsPage = {
          page: data.number ?? page,
          totalPages: data.totalPages ?? 0,
          totalElements: data.totalElements ?? 0,
        }
        return data
      } catch (error) {
        this.error = errorMessage(error, t('miscUi.stores.loadLogsFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },

    async updateUserRole(userId, role) {
      await adminService.updateUserRole(userId, role)
    },

    async updateUserEnabled(userId, enabled) {
      await adminService.updateUserEnabled(userId, enabled)
    },

    async updateUser(userId, payload) {
      await adminService.updateUser(userId, payload)
    },

    async deleteUser(userId) {
      await adminService.deleteUser(userId)
    },

    async toggleThreadVisibility(id) {
      await adminService.toggleThreadVisibility(id)
    },

    /** Resolves to the pin result: the thread and the one it displaced (replacedThreadId). */
    async pinThread(id, pinned) {
      return (await adminService.pinThread(id, pinned)).data.data
    },

    async lockThread(id) {
      await adminService.updateThreadStatus(id, 'LOCKED')
    },

    async deleteThread(id) {
      await adminService.deleteThread(id)
    },

    async toggleCommentVisibility(id) {
      await adminService.toggleCommentVisibility(id)
    },

    async deleteComment(id) {
      await adminService.deleteComment(id)
    },
  },
})
