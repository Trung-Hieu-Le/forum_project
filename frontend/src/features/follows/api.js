import api from '@/shared/api/http.js'
import { PER_PAGE } from '@/shared/constants/pagination.js'

export const followService = {
  isThreadFollowed(threadId) {
    return api.get(`/threads/${threadId}/follow`)
  },
  followThread(threadId) {
    return api.put(`/threads/${threadId}/follow`)
  },
  unfollowThread(threadId) {
    return api.delete(`/threads/${threadId}/follow`)
  },
  followUser(userId) {
    return api.put(`/users/${userId}/follow`)
  },
  unfollowUser(userId) {
    return api.delete(`/users/${userId}/follow`)
  },
  followedThreads(page = 0, size = PER_PAGE) {
    return api.get('/me/follows/threads', { params: { page, size } })
  },
  followedUsers(page = 0, size = PER_PAGE) {
    return api.get('/me/follows/users', { params: { page, size } })
  },
}
