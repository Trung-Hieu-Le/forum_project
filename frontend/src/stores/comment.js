import { defineStore } from 'pinia'
import { commentService } from '../services/commentService'
import { PER_PAGE } from '../constants/pagination'

let fetchRequestSeq = 0

export const useCommentStore = defineStore('comment', {
  state: () => ({
    commentsByThreadId: {},
    paginationByThreadId: {},
    loadingList: false,
    mutating: false,
    error: null
  }),

  getters: {
    loading: (state) => state.loadingList || state.mutating,

    getCommentsByThreadId: (state) => (threadId) => {
      return state.commentsByThreadId[threadId] || []
    },
    getCommentPagination: (state) => (threadId) => {
      return state.paginationByThreadId[threadId] || {
        page: 0,
        totalPages: 0
      }
    },
    hasMoreComments: (state) => (threadId) => {
      const p = state.paginationByThreadId[threadId]
      if (!p) return false
      return p.page < p.totalPages - 1
    }
  },

  actions: {
    _updateCommentInTree(threadId, commentId, updater) {
      const comments = this.commentsByThreadId[threadId]
      if (!comments) return

      const targetId = Number(commentId)
      const updateRecursive = (list) => {
        for (let i = 0; i < list.length; i++) {
          if (Number(list[i].id) === targetId) {
            list[i] = updater(list[i])
            return true
          }
          if (list[i].replies?.length && updateRecursive(list[i].replies)) {
            return true
          }
        }
        return false
      }
      updateRecursive(comments)
    },

    _countSubtree(comment) {
      const replies = comment.replies || []
      return 1 + replies.reduce((sum, reply) => sum + this._countSubtree(reply), 0)
    },

    _findCommentById(threadId, commentId) {
      const targetId = Number(commentId)
      const find = (list) => {
        for (const c of list) {
          if (Number(c.id) === targetId) return c
          if (c.replies?.length) {
            const found = find(c.replies)
            if (found) return found
          }
        }
        return null
      }
      return find(this.commentsByThreadId[threadId] || [])
    },

    async fetchComments(threadId, page = 0, size = PER_PAGE, append = false) {
      const requestId = ++fetchRequestSeq
      this.loadingList = true
      this.error = null
      try {
        const response = await commentService.fetchComments(threadId, page, size)
        if (requestId !== fetchRequestSeq) return

        const { content, pageable, totalPages } = response.data.data

        if (append && this.commentsByThreadId[threadId]) {
          this.commentsByThreadId[threadId] = [
            ...this.commentsByThreadId[threadId],
            ...content
          ]
        } else {
          this.commentsByThreadId[threadId] = content
        }

        this.paginationByThreadId[threadId] = {
          page: pageable.pageNumber,
          totalPages
        }

        return response
      } catch (error) {
        if (requestId !== fetchRequestSeq) return
        this.error = error.response?.data?.message || 'Failed to fetch comments'
        throw error
      } finally {
        if (requestId === fetchRequestSeq) {
          this.loadingList = false
        }
      }
    },

    async loadMoreComments(threadId) {
      const pagination = this.paginationByThreadId[threadId]
      if (!pagination || pagination.page >= pagination.totalPages - 1 || this.loadingList) {
        return
      }
      await this.fetchComments(threadId, pagination.page + 1, PER_PAGE, true)
    },

    async createComment(threadId, commentData) {
      this.mutating = true
      this.error = null
      try {
        const response = await commentService.createComment(threadId, commentData)
        const newComment = response.data.data

        if (!this.commentsByThreadId[threadId]) {
          this.commentsByThreadId[threadId] = []
        }

        if (commentData.parentCommentId) {
          this._updateCommentInTree(threadId, commentData.parentCommentId, (parent) => ({
            ...parent,
            replies: [...(parent.replies || []), newComment]
          }))
        } else {
          this.commentsByThreadId[threadId].push(newComment)
        }

        return newComment
      } catch (error) {
        this.error = error.response?.data?.message || 'Failed to create comment'
        throw error
      } finally {
        this.mutating = false
      }
    },

    async updateComment(commentId, commentData, threadId) {
      this.mutating = true
      this.error = null
      try {
        const response = await commentService.updateComment(commentId, commentData)
        const updatedComment = response.data.data

        if (threadId) {
          this._updateCommentInTree(threadId, commentId, () => ({
            ...updatedComment,
            replies: this._findReplies(threadId, commentId)
          }))
        }

        return updatedComment
      } catch (error) {
        this.error = error.response?.data?.message || 'Failed to update comment'
        throw error
      } finally {
        this.mutating = false
      }
    },

    _findReplies(threadId, commentId) {
      const targetId = Number(commentId)
      const find = (list) => {
        for (const c of list) {
          if (Number(c.id) === targetId) return c.replies || []
          if (c.replies?.length) {
            const found = find(c.replies)
            if (found) return found
          }
        }
        return null
      }
      return find(this.commentsByThreadId[threadId] || []) || []
    },

    async deleteComment(threadId, commentId) {
      this.mutating = true
      this.error = null
      try {
        const existing = this._findCommentById(threadId, commentId)
        const removedCount = existing ? this._countSubtree(existing) : 1

        await commentService.deleteComment(commentId)
        const targetId = Number(commentId)
        const removeRecursive = (list) => {
          const next = list.filter((c) => Number(c.id) !== targetId)
          for (const c of next) {
            if (c.replies?.length) {
              c.replies = removeRecursive(c.replies)
            }
          }
          return next
        }
        if (this.commentsByThreadId[threadId]) {
          this.commentsByThreadId[threadId] = removeRecursive(
            this.commentsByThreadId[threadId]
          )
        }
        return removedCount
      } catch (error) {
        this.error = error.response?.data?.message || 'Failed to delete comment'
        throw error
      } finally {
        this.mutating = false
      }
    },

    async toggleCommentVisibility(threadId, commentId) {
      this.error = null
      try {
        const response = await commentService.toggleCommentVisibility(commentId)
        const updated = response.data.data
        this._updateCommentInTree(threadId, commentId, (c) => ({
          ...updated,
          replies: c.replies
        }))
        return updated
      } catch (error) {
        this.error = error.response?.data?.message || 'Failed to toggle comment visibility'
        throw error
      }
    },

    clearComments(threadId) {
      fetchRequestSeq += 1
      if (threadId) {
        delete this.commentsByThreadId[threadId]
        delete this.paginationByThreadId[threadId]
      } else {
        this.commentsByThreadId = {}
        this.paginationByThreadId = {}
      }
    }
  }
})
