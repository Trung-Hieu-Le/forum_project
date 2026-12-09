<template>
  <h2 class="section-title">{{ t('settings.passwordTitle') }}</h2>

  <form class="password-form" @submit.prevent="handleSubmit">
    <div class="form-group">
      <label class="form-label">{{ t('auth.currentPassword') }}</label>
      <input v-model="form.currentPassword" type="password" class="form-control" />
    </div>

    <div class="form-group">
      <label class="form-label">{{ t('auth.newPassword') }}</label>
      <input v-model="form.newPassword" type="password" class="form-control" />
    </div>

    <div class="form-group">
      <label class="form-label">{{ t('auth.confirmPassword') }}</label>
      <input v-model="form.confirmPassword" type="password" class="form-control" />
    </div>

    <button type="submit" class="btn btn-primary" :disabled="loading">
      {{ loading ? t('auth.changingPassword') : t('auth.changePassword') }}
    </button>
  </form>
</template>

<script setup>
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { validatePassword } from '@/shared/utils/password.js'
import { errorMessage } from '@/shared/api/errors.js'

const authStore = useAuthStore()
const { t } = useI18n()
const notification = useNotification()
const loading = ref(false)

const form = ref({
  currentPassword: '',
  newPassword: '',
  confirmPassword: '',
})

const handleSubmit = async () => {
  if (!form.value.currentPassword || !form.value.newPassword || !form.value.confirmPassword) {
    notification.error(t('miscUi.settings.fillAllPasswordFields'))
    return
  }

  const validation = validatePassword(form.value.newPassword)
  if (!validation.valid) {
    notification.error(validation.error)
    return
  }
  if (form.value.newPassword !== form.value.confirmPassword) {
    notification.error(t('authPages.common.passwordsDoNotMatch'))
    return
  }

  loading.value = true
  try {
    const response = await authStore.changePassword(form.value)
    notification.success(response.message || t('settings.passwordChanged'))
    form.value = {
      currentPassword: '',
      newPassword: '',
      confirmPassword: '',
    }
  } catch (error) {
    notification.error(errorMessage(error, t('miscUi.settings.passwordChangeFailed')))
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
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
