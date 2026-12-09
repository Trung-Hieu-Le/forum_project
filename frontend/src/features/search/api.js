import api from '@/shared/api/http.js'

export const searchService = {
  search(query, type = null, page = 0, size = 10) {
    const params = { q: query, page, size }
    if (type) {
      params.type = type
    }
    return api.get('/search', { params })
  },
}
