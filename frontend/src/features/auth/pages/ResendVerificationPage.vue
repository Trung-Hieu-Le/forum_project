<template>
  <div class="auth-page">
    <div class="auth-container">
      <h1 class="auth-title">{{ t('authPages.resend.heading') }}</h1>

      <form class="auth-form" @submit.prevent="handleResend">
        <div class="form-group">
          <label class="form-label">{{ t('auth.email') }}</label>
          <input
            v-model="email"
            type="email"
            class="form-control"
            :placeholder="t('authPages.common.enterYourEmail')"
          />
        </div>

        <button type="submit" class="btn btn-primary btn-block" :disabled="loading">
          {{ loading ? t('authPages.common.sending') : t('authPages.resend.submit') }}
        </button>
      </form>

      <div class="auth-links">
        <router-link to="/login">{{ t('authPages.common.backToLogin') }}</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { errorMessage } from '@/shared/api/errors.js'

const { t } = useI18n()
const authStore = useAuthStore()
const notification = useNotification()
const email = ref('')
const loading = ref(false)

const handleResend = async () => {
  if (!email.value) {
    notification.error(t('authPages.common.pleaseEnterEmail'))
    return
  }

  loading.value = true
  try {
    const response = await authStore.resendVerification(email.value)
    notification.success(response.message)
    email.value = ''
  } catch (error) {
    if (error.response?.status === 429) {
      notification.error(t('authPages.common.tooManyRequests'))
    } else {
      notification.error(errorMessage(error, t('authPages.resend.failed')))
    }
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-page {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  flex: 1;
}

.auth-container {
  width: 100%;
  max-width: 400px;
  background: white;
  padding: 40px;
  border-radius: 8px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
}

.auth-title {
  text-align: center;
  margin-bottom: 30px;
  color: #333;
}

.btn-block {
  width: 100%;
  margin-top: 10px;
}

.auth-links {
  text-align: center;
  margin-top: 20px;
  font-size: 14px;
}

.auth-links a {
  color: #007bff;
  text-decoration: none;
}

.auth-links a:hover {
  text-decoration: underline;
}
</style>
