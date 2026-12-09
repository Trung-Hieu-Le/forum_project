import { defineStore } from 'pinia'
import { searchService } from '@/features/search/api.js'
import { errorMessage } from '@/shared/api/errors.js'
import { t } from '@/shared/i18n/index.js'

const PAGE_SIZE = 10

export const useSearchStore = defineStore('search', {
  state: () => ({
    items: [],
    query: '',
    type: '',
    page: 0,
    totalPages: 0,
    loading: false,
    error: null,
  }),

  getters: {
    hasMore: (state) => state.page < state.totalPages - 1,
  },

  actions: {
    async search(query, type = '') {
      this.query = query.trim()
      this.type = type || ''
      if (!this.query) {
        this.$reset()
        return
      }
      await this._load(0, false)
    },

    async loadMore() {
      if (!this.hasMore || this.loading) return
      await this._load(this.page + 1, true)
    },

    async _load(page, append) {
      this.loading = true
      this.error = null
      try {
        const response = await searchService.search(this.query, this.type || null, page, PAGE_SIZE)
        const data = response.data.data
        this.items = append ? [...this.items, ...(data.content || [])] : data.content || []
        this.page = data.number || 0
        this.totalPages = data.totalPages || 0
      } catch (error) {
        this.error = errorMessage(error, t('miscUi.stores.searchFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },
  },
})
