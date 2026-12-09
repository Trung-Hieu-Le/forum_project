import api from '@/shared/api/http.js'
import { PER_PAGE } from '@/shared/constants/pagination.js'

export const threadService = {
  fetchThreads(page = 0, size = PER_PAGE, sortBy = 'createdAt', sortDir = 'DESC') {
    return api.get('/threads', {
      params: { page, size, sortBy, sortDir },
    })
  },

  getThreadDetail(threadId) {
    return api.get(`/threads/${threadId}`)
  },

  createThread(threadData) {
    return api.post('/threads', threadData)
  },

  updateThread(threadId, threadData) {
    return api.put(`/threads/${threadId}`, threadData)
  },

  deleteThread(threadId) {
    return api.delete(`/threads/${threadId}`)
  },

  toggleThreadVisibility(threadId) {
    return api.patch(`/threads/${threadId}/visibility`)
  },

  searchThreads(query, page = 0, size = PER_PAGE) {
    return api.get('/threads/search', {
      params: { q: query, page, size },
    })
  },

  getUserThreads(userId, page = 0, size = PER_PAGE) {
    return api.get(`/threads/user/${userId}`, { params: { page, size } })
  },

  getThreadsByTopic(topicId, page = 0, size = PER_PAGE) {
    return api.get(`/topics/${topicId}/threads`, {
      params: { page, size },
    })
  },
}
