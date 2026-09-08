import api from './api'
import { PER_PAGE } from '../constants/pagination'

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
  }
}
