<template>
  <h2 class="section-title">{{ t('settings.profileTitle') }}</h2>

  <div class="form-group">
    <label class="form-label">{{ t('settings.avatar') }}</label>
    <AvatarUpload
      :avatar="authStore.user?.avatar"
      :username="authStore.user?.username"
      @uploaded="handleAvatarUploaded"
    />
  </div>

  <form class="profile-form" @submit.prevent="handleSubmit">
    <div class="form-group">
      <label class="form-label">{{ t('auth.fullname') }}</label>
      <input v-model="form.fullname" type="text" class="form-control" />
    </div>

    <div class="form-group">
      <label class="form-label">{{ t('auth.phone') }}</label>
      <input v-model="form.phone" type="text" class="form-control" />
    </div>

    <div class="form-group">
      <label class="form-label">{{ t('auth.email') }}</label>
      <input :value="authStore.user?.email" type="email" class="form-control" disabled />
    </div>

    <button type="submit" class="btn btn-primary" :disabled="loading">
      {{ loading ? t('common.saving') : t('common.save') }}
    </button>
  </form>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import AvatarUpload from '@/features/settings/components/AvatarUpload.vue'
import { errorMessage } from '@/shared/api/errors.js'

const { t } = useI18n()
const authStore = useAuthStore()
const notification = useNotification()
const loading = ref(false)

const form = ref({
  fullname: '',
  phone: '',
})

const syncForm = () => {
  form.value.fullname = authStore.user?.fullname || ''
  form.value.phone = authStore.user?.phone || ''
}

onMounted(syncForm)

const handleAvatarUploaded = (avatarPath, error) => {
  if (error) {
    notification.error(errorMessage(error, t('miscUi.settings.avatarUploadFailed')))
    return
  }
  if (authStore.user) {
    authStore.user = { ...authStore.user, avatar: avatarPath }
  }
  notification.success(t('settings.avatarUploaded'))
}

const handleSubmit = async () => {
  loading.value = true
  try {
    await authStore.updateProfile({
      fullname: form.value.fullname,
      phone: form.value.phone || '',
    })
    notification.success(t('settings.profileSaved'))
  } catch (error) {
    notification.error(errorMessage(error, authStore.error))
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

.form-control:disabled {
  background: #f8f9fa;
  color: #6c757d;
}

.profile-form {
  margin-top: 24px;
}
</style>
