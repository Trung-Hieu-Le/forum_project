import api from '@/shared/api/http.js'
import { PER_PAGE } from '@/shared/constants/pagination.js'

export const adminService = {
  fetchDashboard() {
    return api.get('/admin/dashboard')
  },

  fetchUsers(page = 0, size = PER_PAGE, role = null, keyword = '') {
    return api.get('/admin/users', {
      params: { page, size, role: role || undefined, keyword: keyword || undefined },
    })
  },

  updateUserRole(userId, role) {
    return api.patch(`/admin/users/${userId}/role`, { role })
  },

  updateUserEnabled(userId, enabled) {
    return api.patch(`/admin/users/${userId}/enabled`, { enabled })
  },

  updateUser(userId, payload) {
    return api.put(`/admin/users/${userId}`, payload)
  },

  deleteUser(userId) {
    return api.delete(`/admin/users/${userId}`)
  },

  fetchModerationThreads(page = 0, size = PER_PAGE, status = null, visibility = null) {
    return api.get('/admin/moderation/threads', {
      params: { page, size, status: status || undefined, visibility: visibility || undefined },
    })
  },

  fetchHiddenComments(page = 0, size = PER_PAGE) {
    return api.get('/admin/moderation/comments', { params: { page, size } })
  },

  toggleThreadVisibility(threadId) {
    return api.patch(`/admin/moderation/threads/${threadId}/visibility`)
  },

  pinThread(threadId, pinned) {
    return api.patch(`/admin/moderation/threads/${threadId}/pin`, { pinned })
  },

  updateThreadStatus(threadId, status) {
    return api.patch(`/admin/moderation/threads/${threadId}/status`, { status })
  },

  deleteThread(threadId) {
    return api.delete(`/admin/moderation/threads/${threadId}`)
  },

  toggleCommentVisibility(commentId) {
    return api.patch(`/admin/moderation/comments/${commentId}/visibility`)
  },

  deleteComment(commentId) {
    return api.delete(`/admin/moderation/comments/${commentId}`)
  },

  fetchModerationLogs(page = 0, size = PER_PAGE, actorId = null, targetType = null) {
    return api.get('/admin/moderation/logs', {
      params: { page, size, actorId: actorId || undefined, targetType: targetType || undefined },
    })
  },
}
