import api from '@/shared/api/http.js'

export const topicService = {
  fetchTopics() {
    return api.get('/topics')
  },

  getTopicById(topicId) {
    return api.get(`/topics/${topicId}`)
  },

  // Staff only (the backend enforces it).
  createTopic(payload) {
    return api.post('/admin/topics', payload)
  },

  updateTopic(topicId, payload) {
    return api.put(`/admin/topics/${topicId}`, payload)
  },

  deleteTopic(topicId) {
    return api.delete(`/admin/topics/${topicId}`)
  },
}
