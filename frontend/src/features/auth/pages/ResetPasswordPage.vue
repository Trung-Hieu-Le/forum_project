<template>
  <div class="auth-page">
    <div class="auth-container">
      <h1 class="auth-title">{{ t('authPages.reset.heading') }}</h1>

      <form class="auth-form" @submit.prevent="handleResetPassword">
        <div class="form-group">
          <label class="form-label">{{ t('authPages.reset.tokenLabel') }} *</label>
          <input
            v-model="formData.token"
            type="text"
            class="form-control"
            :placeholder="t('authPages.reset.tokenPlaceholder')"
          />
          <span v-if="errors.token" class="error-message">{{ errors.token }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">{{ t('auth.newPassword') }} *</label>
          <input
            v-model="formData.newPassword"
            type="password"
            class="form-control"
            :placeholder="t('authPages.reset.newPasswordPlaceholder')"
          />
          <span v-if="errors.newPassword" class="error-message">{{ errors.newPassword }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">{{ t('auth.confirmPassword') }} *</label>
          <input
            v-model="formData.confirmPassword"
            type="password"
            class="form-control"
            :placeholder="t('authPages.reset.confirmPlaceholder')"
          />
          <span v-if="errors.confirmPassword" class="error-message">{{
            errors.confirmPassword
          }}</span>
        </div>

        <button type="submit" class="btn btn-primary btn-block" :disabled="loading">
          {{ loading ? t('authPages.reset.resetting') : t('authPages.reset.submit') }}
        </button>
      </form>

      <div class="auth-links">
        <router-link to="/login">{{ t('authPages.common.backToLogin') }}</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { validatePassword } from '@/shared/utils/password.js'
import { errorMessage } from '@/shared/api/errors.js'

const { t } = useI18n()
const authStore = useAuthStore()
const route = useRoute()
const router = useRouter()
const notification = useNotification()

const formData = ref({
  token: '',
  newPassword: '',
  confirmPassword: '',
})

const errors = ref({})
const loading = ref(false)

const validateToken = (token) => {
  if (!token) {
    return { valid: false, error: t('authPages.reset.tokenRequired') }
  }
  const tokenRegex = /^[a-zA-Z0-9_-]+$/
  if (!tokenRegex.test(token)) {
    return { valid: false, error: t('authPages.reset.invalidTokenFormat') }
  }
  if (token.length > 500) {
    return { valid: false, error: t('authPages.reset.tokenTooLong') }
  }
  return { valid: true }
}

onMounted(() => {
  if (route.query.token) {
    const validation = validateToken(route.query.token)
    if (validation.valid) {
      formData.value.token = route.query.token
      router.replace({ path: route.path, query: {} })
    } else {
      errors.value.token = validation.error
      notification.error(validation.error)
    }
  }
})

let redirectTimer = null
onBeforeUnmount(() => clearTimeout(redirectTimer))

const handleResetPassword = async () => {
  errors.value = {}

  if (!formData.value.token) {
    errors.value.token = t('authPages.reset.tokenRequired')
    notification.error(t('authPages.reset.pleaseProvideToken'))
    return
  }
  const tokenValidation = validateToken(formData.value.token)
  if (!tokenValidation.valid) {
    errors.value.token = tokenValidation.error
    notification.error(tokenValidation.error)
    return
  }

  const passwordValidation = validatePassword(formData.value.newPassword)
  if (!passwordValidation.valid) {
    errors.value.newPassword = passwordValidation.error
    notification.error(passwordValidation.error)
    return
  }

  if (!formData.value.confirmPassword) {
    errors.value.confirmPassword = t('authPages.common.pleaseConfirmPassword')
    notification.error(t('authPages.common.pleaseConfirmPassword'))
    return
  }
  if (formData.value.newPassword !== formData.value.confirmPassword) {
    errors.value.confirmPassword = t('authPages.common.passwordsDoNotMatch')
    notification.error(t('authPages.common.passwordsDoNotMatch'))
    return
  }

  loading.value = true
  try {
    const response = await authStore.resetPassword(formData.value)
    notification.success(response.message || t('authPages.reset.success'))

    redirectTimer = setTimeout(() => {
      router.push('/login')
    }, 2000)
  } catch (error) {
    const message = errorMessage(error, t('authPages.reset.failed'))
    notification.error(message)
    errors.value = error.response?.data?.errors || {}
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
