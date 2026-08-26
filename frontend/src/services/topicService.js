import api from './api'

export const topicService = {
  fetchTopics() {
    return api.get('/topics')
  },

  getTopicById(topicId) {
    return api.get(`/topics/${topicId}`)
  }
}
