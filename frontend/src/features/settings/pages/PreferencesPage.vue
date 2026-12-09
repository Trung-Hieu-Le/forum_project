<template>
  <h2 class="section-title">{{ t('settings.preferencesTitle') }}</h2>

  <form @submit.prevent="handleSubmit">
    <div class="form-group">
      <label class="form-label">{{ t('settings.languageLabel') }}</label>
      <select v-model="form.preferredLanguage" class="form-control">
        <option value="en">English</option>
        <option value="vi">Tiếng Việt</option>
        <option value="ja">日本語</option>
      </select>
    </div>

    <button type="submit" class="btn btn-primary" :disabled="loading">
      {{ loading ? t('common.saving') : t('common.save') }}
    </button>
  </form>

  <section v-if="!authStore.isAdmin" class="danger-zone">
    <h3>{{ t('account.disableTitle') }}</h3>
    <p>{{ t('account.disableHint') }}</p>
    <button type="button" class="btn btn-danger" @click="disableAccount">
      {{ t('account.disable') }}
    </button>
  </section>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useSettingStore } from '@/features/settings/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { errorMessage } from '@/shared/api/errors.js'
import { applyLocale } from '@/shared/i18n/index.js'

const { t } = useI18n()
const authStore = useAuthStore()
const settingStore = useSettingStore()
const notification = useNotification()
const loading = ref(false)

const form = ref({
  preferredLanguage: 'en',
})

const disableAccount = async () => {
  if (!window.confirm(t('account.confirmDisable'))) return
  try {
    await authStore.disableAccount()
    notification.success(t('account.disabledDone'))
  } catch (error) {
    notification.error(errorMessage(error, t('account.failed')))
  }
}

const syncForm = (settings) => {
  form.value = {
    preferredLanguage: settings.preferredLanguage || 'en',
  }
}

onMounted(async () => {
  try {
    const settings = await settingStore.fetchSettings()
    syncForm(settings)
  } catch (error) {
    notification.error(errorMessage(error, t('miscUi.settings.loadPreferencesFailed')))
  }
})

const handleSubmit = async () => {
  loading.value = true
  try {
    await settingStore.updateSettings(form.value)
    await applyLocale(form.value.preferredLanguage)
    if (authStore.user) {
      authStore.user = {
        ...authStore.user,
        preferredLanguage: form.value.preferredLanguage,
      }
    }
    notification.success(t('settings.preferencesSaved'))
  } catch (error) {
    notification.error(errorMessage(error, settingStore.error))
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.danger-zone {
  margin-top: 32px;
  padding-top: 20px;
  border-top: 1px solid #e0e0e0;
}

.danger-zone h3 {
  margin: 0 0 8px;
}

.danger-zone p {
  margin: 0 0 12px;
  color: #666;
}

.btn-danger {
  padding: 8px 16px;
  border: none;
  border-radius: 6px;
  background: #dc3545;
  color: white;
  cursor: pointer;
}

.section-title {
  margin: 0 0 24px;
  font-size: 22px;
}

.form-group {
  margin-bottom: 20px;
}

.form-label {
  display: block;
  margin-bottom: 8px;
  font-weight: 500;
}

.form-control {
  width: 100%;
  padding: 10px 12px;
  border: 1px solid #ced4da;
  border-radius: 6px;
  font-size: 14px;
}
</style>
