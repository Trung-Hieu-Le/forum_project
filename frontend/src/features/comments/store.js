import { defineStore } from 'pinia'
import { commentService } from '@/features/comments/api.js'
import { PER_PAGE, LOAD_MORE_MIN_MS } from '@/shared/constants/pagination.js'
import { waitRemaining } from '@/shared/utils/delay.js'
import { errorMessage } from '@/shared/api/errors.js'
import { t } from '@/shared/i18n/index.js'

let fetchRequestSeq = 0

export const useCommentStore = defineStore('comment', {
  state: () => ({
    commentsByThreadId: {},
    paginationByThreadId: {},
    loadingList: false,
    mutating: false,
    error: null,
  }),

  getters: {
    loading: (state) => state.loadingList || state.mutating,

    getCommentsByThreadId: (state) => (threadId) => {
      return state.commentsByThreadId[threadId] || []
    },
    getCommentPagination: (state) => (threadId) => {
      return (
        state.paginationByThreadId[threadId] || {
          page: 0,
          totalPages: 0,
        }
      )
    },
    hasMoreComments: (state) => (threadId) => {
      const p = state.paginationByThreadId[threadId]
      if (!p) return false
      return p.page < p.totalPages - 1
    },
  },

  actions: {
    _locateInTree(threadId, commentId) {
      const comments = this.commentsByThreadId[threadId]
      if (!comments) return null

      const targetId = Number(commentId)
      const locate = (list) => {
        for (let i = 0; i < list.length; i++) {
          if (Number(list[i].id) === targetId) {
            return { node: list[i], parentList: list, index: i }
          }
          if (list[i].replies?.length) {
            const found = locate(list[i].replies)
            if (found) return found
          }
        }
        return null
      }
      return locate(comments)
    },

    _countSubtree(comment) {
      const replies = comment.replies || []
      return 1 + replies.reduce((sum, reply) => sum + this._countSubtree(reply), 0)
    },

    _updateCommentInTree(threadId, commentId, updater) {
      const located = this._locateInTree(threadId, commentId)
      if (!located) return
      located.parentList[located.index] = updater(located.node)
    },

    async fetchComments(threadId, page = 0, size = PER_PAGE, append = false) {
      const requestId = ++fetchRequestSeq
      const startedAt = Date.now()
      this.loadingList = true
      this.error = null
      try {
        const response = await commentService.fetchComments(threadId, page, size)
        if (append) await waitRemaining(startedAt, LOAD_MORE_MIN_MS)
        if (requestId !== fetchRequestSeq) return

        const { content, number, totalPages } = response.data.data

        if (append && this.commentsByThreadId[threadId]) {
          this.commentsByThreadId[threadId] = [...this.commentsByThreadId[threadId], ...content]
        } else {
          this.commentsByThreadId[threadId] = content
        }

        this.paginationByThreadId[threadId] = {
          page: number,
          totalPages,
        }

        return response
      } catch (error) {
        if (requestId !== fetchRequestSeq) return
        this.error = errorMessage(error, t('commentsUi.errors.fetch'))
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
            replies: [...(parent.replies || []), newComment],
          }))
        } else {
          this.commentsByThreadId[threadId].push(newComment)
        }

        return newComment
      } catch (error) {
        this.error = errorMessage(error, t('commentsUi.errors.create'))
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
          this._updateCommentInTree(threadId, commentId, (existing) => ({
            ...updatedComment,
            replies: existing.replies || [],
          }))
        }

        return updatedComment
      } catch (error) {
        this.error = errorMessage(error, t('commentsUi.errors.update'))
        throw error
      } finally {
        this.mutating = false
      }
    },

    async deleteComment(threadId, commentId) {
      this.mutating = true
      this.error = null
      try {
        const located = this._locateInTree(threadId, commentId)
        const removedCount = located ? this._countSubtree(located.node) : 1

        await commentService.deleteComment(commentId)

        if (located) {
          located.parentList.splice(located.index, 1)
        }

        return removedCount
      } catch (error) {
        this.error = errorMessage(error, t('commentsUi.errors.delete'))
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
          replies: c.replies,
        }))
        return updated
      } catch (error) {
        this.error = errorMessage(error, t('commentsUi.errors.toggleVisibility'))
        throw error
      }
    },

    onSessionReset() {
      fetchRequestSeq += 1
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
    },
  },
})
