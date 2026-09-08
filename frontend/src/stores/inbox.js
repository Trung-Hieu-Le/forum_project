import { defineStore } from 'pinia'
import { notificationService } from '../services/notificationService'
import { PER_PAGE } from '../constants/pagination'

export const useInboxStore = defineStore('inbox', {
  state: () => ({
    items: [],
    unreadCount: 0,
    pagination: {
      page: 0,
      totalPages: 0,
      totalElements: 0
    },
    loading: false,
    error: null
  }),

  getters: {
    hasUnread: (state) => state.unreadCount > 0
  },

  actions: {
    reset() {
      this.items = []
      this.unreadCount = 0
      this.pagination = { page: 0, totalPages: 0, totalElements: 0 }
      this.error = null
    },

    async fetchNotifications(page = 0, size = PER_PAGE) {
      this.loading = true
      this.error = null
      try {
        const response = await notificationService.fetchNotifications(page, size)
        const { content, pageable, totalElements, totalPages } = response.data.data
        this.items = content || []
        this.pagination = {
          page: pageable?.pageNumber ?? page,
          totalPages: totalPages ?? 0,
          totalElements: totalElements ?? 0
        }
        try {
          await this.fetchUnreadCount()
        } catch (countError) {
          console.error('Failed to sync unread count', countError)
        }
      } catch (error) {
        this.error = error.response?.data?.message || 'Failed to fetch notifications'
        throw error
      } finally {
        this.loading = false
      }
    },

    async fetchUnreadCount() {
      const response = await notificationService.unreadCount()
      this.unreadCount = response.data.data.unreadCount ?? 0
    },

    prependFromSocket(notification) {
      if (!notification?.id) return
      const exists = this.items.some((item) => Number(item.id) === Number(notification.id))
      if (exists) return
      this.items = [notification, ...this.items]
      if (!notification.read) {
        this.unreadCount += 1
      }
    },

    async markRead(id) {
      const response = await notificationService.markRead(id)
      const updated = response.data.data
      this.items = this.items.map((item) =>
        Number(item.id) === Number(id) ? { ...item, ...updated } : item
      )
      await this.fetchUnreadCount()
      return updated
    },

    async markAllRead() {
      await notificationService.markAllRead()
      this.items = this.items.map((item) => ({ ...item, read: true }))
      this.unreadCount = 0
    }
  }
})
