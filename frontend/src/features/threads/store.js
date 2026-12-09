import { defineStore } from 'pinia'
import { threadService } from '@/features/threads/api.js'
import { PER_PAGE, LOAD_MORE_MIN_MS } from '@/shared/constants/pagination.js'
import { waitRemaining } from '@/shared/utils/delay.js'
import { errorMessage } from '@/shared/api/errors.js'
import { t } from '@/shared/i18n/index.js'

let detailRequestSeq = 0
let listRequestSeq = 0

export const useThreadStore = defineStore('thread', {
  state: () => ({
    threads: [],
    currentThread: null,
    pagination: {
      page: 0,
      size: PER_PAGE,
      totalElements: 0,
      totalPages: 0,
    },
    loading: false,
    error: null,
    sortBy: 'createdAt',
    sortDir: 'DESC',
    searchQuery: '',
  }),

  getters: {
    hasNextPage: (state) => state.pagination.page < state.pagination.totalPages - 1,
  },

  actions: {
    _applyPageResponse({ content, number, size, totalElements, totalPages }, append = false) {
      this.threads = append ? [...this.threads, ...content] : content
      this.pagination = {
        page: number,
        size,
        totalElements,
        totalPages,
      }
    },

    invalidateDetailRequest() {
      detailRequestSeq += 1
      this.currentThread = null
    },

    async fetchThreads(page = 0, size = PER_PAGE, append = false) {
      const requestId = ++listRequestSeq
      const startedAt = Date.now()
      this.loading = true
      this.error = null
      this.searchQuery = ''
      try {
        const response = await threadService.fetchThreads(page, size, this.sortBy, this.sortDir)
        if (append) await waitRemaining(startedAt, LOAD_MORE_MIN_MS)
        if (requestId !== listRequestSeq) return
        this._applyPageResponse(response.data.data, append)
      } catch (error) {
        if (requestId !== listRequestSeq) return
        this.error = errorMessage(error, t('threadsUi.errors.fetchThreads'))
        throw error
      } finally {
        if (requestId === listRequestSeq) {
          this.loading = false
        }
      }
    },

    async loadMoreThreads() {
      if (!this.hasNextPage || this.loading) return
      const nextPage = this.pagination.page + 1
      if (this.searchQuery.trim()) {
        await this.searchThreads(this.searchQuery, nextPage, PER_PAGE, true)
      } else {
        await this.fetchThreads(nextPage, PER_PAGE, true)
      }
    },

    async getThreadDetail(threadId) {
      const requestId = ++detailRequestSeq
      this.loading = true
      this.error = null
      this.currentThread = null
      try {
        const response = await threadService.getThreadDetail(threadId)
        if (requestId !== detailRequestSeq) return
        this.currentThread = response.data.data
      } catch (error) {
        if (requestId !== detailRequestSeq) return
        this.currentThread = null
        this.error = errorMessage(error, t('threadsUi.errors.fetchThreadDetail'))
        throw error
      } finally {
        if (requestId === detailRequestSeq) {
          this.loading = false
        }
      }
    },

    async createThread(threadData) {
      this.loading = true
      this.error = null
      try {
        const response = await threadService.createThread(threadData)
        const created = response.data.data
        // Pinned threads stay on top: insert the new thread right after the pinned group.
        const firstUnpinned = this.threads.findIndex((t) => !t.pinned)
        this.threads.splice(firstUnpinned === -1 ? this.threads.length : firstUnpinned, 0, created)
        return response.data.data
      } catch (error) {
        this.error = errorMessage(error, t('threadsUi.errors.createThread'))
        throw error
      } finally {
        this.loading = false
      }
    },

    async updateThread(threadId, threadData) {
      this.loading = true
      this.error = null
      try {
        const response = await threadService.updateThread(threadId, threadData)
        const id = Number(threadId)
        const index = this.threads.findIndex((t) => Number(t.id) === id)
        if (index >= 0) {
          this.threads[index] = response.data.data
        }
        if (this.currentThread && Number(this.currentThread.id) === id) {
          this.currentThread = response.data.data
        }
        return response.data.data
      } catch (error) {
        this.error = errorMessage(error, t('threadsUi.errors.updateThread'))
        throw error
      } finally {
        this.loading = false
      }
    },

    async deleteThread(threadId) {
      this.loading = true
      this.error = null
      try {
        await threadService.deleteThread(threadId)
        const id = Number(threadId)
        this.threads = this.threads.filter((t) => Number(t.id) !== id)
        if (this.currentThread && Number(this.currentThread.id) === id) {
          this.currentThread = null
        }
      } catch (error) {
        this.error = errorMessage(error, t('threadsUi.errors.deleteThread'))
        throw error
      } finally {
        this.loading = false
      }
    },

    async toggleThreadVisibility(threadId) {
      this.error = null
      try {
        const response = await threadService.toggleThreadVisibility(threadId)
        const updated = response.data.data
        const id = Number(threadId)
        const index = this.threads.findIndex((t) => Number(t.id) === id)
        if (index >= 0) {
          this.threads[index] = updated
        }
        if (this.currentThread && Number(this.currentThread.id) === id) {
          this.currentThread = updated
        }
        return updated
      } catch (error) {
        this.error = errorMessage(error, t('threadsUi.errors.toggleVisibility'))
        throw error
      }
    },

    async searchThreads(query, page = 0, size = PER_PAGE, append = false) {
      const requestId = ++listRequestSeq
      const startedAt = Date.now()
      this.loading = true
      this.error = null
      this.searchQuery = query
      try {
        const response = await threadService.searchThreads(query, page, size)
        if (append) await waitRemaining(startedAt, LOAD_MORE_MIN_MS)
        if (requestId !== listRequestSeq) return
        this._applyPageResponse(response.data.data, append)
      } catch (error) {
        if (requestId !== listRequestSeq) return
        this.error = errorMessage(error, t('threadsUi.errors.searchThreads'))
        throw error
      } finally {
        if (requestId === listRequestSeq) {
          this.loading = false
        }
      }
    },

    setSortBy(sortBy, sortDir = 'DESC') {
      this.sortBy = sortBy
      this.sortDir = sortDir
    },

    updateCommentCount(threadId, count) {
      const id = Number(threadId)
      if (this.currentThread && Number(this.currentThread.id) === id) {
        this.currentThread = { ...this.currentThread, commentCount: count }
      }
      const index = this.threads.findIndex((t) => Number(t.id) === id)
      if (index >= 0) {
        this.threads[index] = { ...this.threads[index], commentCount: count }
      }
    },

    onSessionReset() {
      listRequestSeq += 1
      detailRequestSeq += 1
    },

    resetThreads() {
      listRequestSeq += 1
      this.threads = []
      this.currentThread = null
      this.pagination = {
        page: 0,
        size: PER_PAGE,
        totalElements: 0,
        totalPages: 0,
      }
      this.searchQuery = ''
      this.error = null
    },
  },
})
