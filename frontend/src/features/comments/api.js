import api from '@/shared/api/http.js'
import { PER_PAGE } from '@/shared/constants/pagination.js'

export const commentService = {
  fetchComments(threadId, page = 0, size = PER_PAGE) {
    return api.get(`/threads/${threadId}/comments`, {
      params: { page, size },
    })
  },

  createComment(threadId, commentData) {
    return api.post(`/threads/${threadId}/comments`, commentData)
  },

  updateComment(commentId, commentData) {
    return api.put(`/comments/${commentId}`, commentData)
  },

  deleteComment(commentId) {
    return api.delete(`/comments/${commentId}`)
  },

  toggleCommentVisibility(commentId) {
    return api.patch(`/comments/${commentId}/visibility`)
  },
}
