import { defineStore } from 'pinia'
import { settingService } from '@/features/settings/api.js'
import { errorMessage } from '@/shared/api/errors.js'
import { t } from '@/shared/i18n/index.js'

export const useSettingStore = defineStore('setting', {
  state: () => ({
    settings: null,
    loading: false,
    error: null,
  }),

  actions: {
    async fetchSettings() {
      this.loading = true
      this.error = null
      try {
        const response = await settingService.getSettings()
        this.settings = response.data.data
        return this.settings
      } catch (error) {
        this.error = errorMessage(error, t('miscUi.stores.loadSettingsFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },

    async updateSettings(data) {
      this.loading = true
      this.error = null
      try {
        const response = await settingService.updateSettings(data)
        this.settings = response.data.data
        return response.data
      } catch (error) {
        this.error = errorMessage(error, t('miscUi.stores.updateSettingsFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },

    async uploadAvatar(file) {
      const response = await settingService.uploadAvatar(file)
      return response.data.data.avatar
    },
  },
})
