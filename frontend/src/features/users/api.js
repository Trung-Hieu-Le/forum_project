import api from '@/shared/api/http.js'
import { PER_PAGE } from '@/shared/constants/pagination.js'

export const userService = {
  getProfile(userId) {
    return api.get(`/users/${userId}`)
  },

  getComments(userId, page = 0, size = PER_PAGE) {
    return api.get(`/users/${userId}/comments`, { params: { page, size } })
  },
}
