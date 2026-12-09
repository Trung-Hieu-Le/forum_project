import api from '@/shared/api/http.js'
import { PER_PAGE } from '@/shared/constants/pagination.js'

export const notificationService = {
  fetchNotifications(page = 0, size = PER_PAGE) {
    return api.get('/notifications', { params: { page, size } })
  },

  unreadCount() {
    return api.get('/notifications/unread-count')
  },

  markRead(id) {
    return api.patch(`/notifications/${id}/read`)
  },

  markAllRead() {
    return api.post('/notifications/read-all')
  },
}
