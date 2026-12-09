import { defineStore } from 'pinia'
import { topicService } from '@/features/topics/api.js'
import { errorMessage } from '@/shared/api/errors.js'
import { t } from '@/shared/i18n/index.js'

export const useTopicStore = defineStore('topic', {
  state: () => ({
    items: [],
    loading: false,
    error: null,
  }),

  actions: {
    async fetchTopics() {
      this.loading = true
      this.error = null
      try {
        const response = await topicService.fetchTopics()
        this.items = response.data.data || []
        return this.items
      } catch (error) {
        this.error = errorMessage(error, t('miscUi.stores.loadTopicsFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },

    // Mutations re-fetch so counters (threadCount) stay server-authoritative.
    async createTopic(payload) {
      await topicService.createTopic(payload)
      await this.fetchTopics()
    },

    async updateTopic(topicId, payload) {
      await topicService.updateTopic(topicId, payload)
      await this.fetchTopics()
    },

    async deleteTopic(topicId) {
      await topicService.deleteTopic(topicId)
      await this.fetchTopics()
    },
  },
})
