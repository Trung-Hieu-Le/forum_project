<template>
  <div class="auth-page">
    <div class="auth-container">
      <h1 class="auth-title">{{ t('auth.registerTitle') }}</h1>

      <form class="auth-form" @submit.prevent="handleRegister">
        <div class="form-group">
          <label class="form-label">{{ t('auth.username') }} *</label>
          <input
            v-model="formData.username"
            type="text"
            class="form-control"
            :maxlength="limits.username.max"
            :placeholder="t('authPages.common.enterUsername')"
          />
          <span v-if="errors.username" class="error-message">{{ errors.username }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">{{ t('auth.email') }} *</label>
          <input
            v-model="formData.email"
            type="email"
            class="form-control"
            :placeholder="t('authPages.register.enterEmail')"
          />
          <span v-if="errors.email" class="error-message">{{ errors.email }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">{{ t('auth.fullname') }} *</label>
          <input
            v-model="formData.fullname"
            type="text"
            class="form-control"
            :maxlength="limits.fullname.max"
            :placeholder="t('authPages.register.enterFullName')"
          />
          <span v-if="errors.fullname" class="error-message">{{ errors.fullname }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">{{ t('auth.phone') }}</label>
          <input
            v-model="formData.phone"
            type="text"
            class="form-control"
            :placeholder="t('authPages.register.enterPhone')"
          />
          <span v-if="errors.phone" class="error-message">{{ errors.phone }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">{{ t('auth.password') }} *</label>
          <input
            v-model="formData.password"
            type="password"
            class="form-control"
            :placeholder="t('authPages.common.enterPassword')"
          />
          <span v-if="errors.password" class="error-message">{{ errors.password }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">{{ t('auth.confirmPassword') }} *</label>
          <input
            v-model="formData.confirmPassword"
            type="password"
            class="form-control"
            :placeholder="t('authPages.register.confirmPasswordPlaceholder')"
          />
          <span v-if="errors.confirmPassword" class="error-message">{{
            errors.confirmPassword
          }}</span>
        </div>

        <button type="submit" class="btn btn-primary btn-block" :disabled="loading">
          {{ loading ? t('auth.registering') : t('nav.register') }}
        </button>
      </form>

      <div class="auth-links">
        <router-link to="/login">{{ t('auth.hasAccount') }}</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { validatePassword } from '@/shared/utils/password.js'
import { limits, inRange, matchesPhone } from '@/shared/api/limits.js'
import { errorMessage } from '@/shared/api/errors.js'

const { t } = useI18n()
const router = useRouter()
const authStore = useAuthStore()
const notification = useNotification()

const formData = ref({
  username: '',
  email: '',
  fullname: '',
  phone: '',
  password: '',
  confirmPassword: '',
})

const errors = ref({})
const loading = ref(false)

let redirectTimer = null
onBeforeUnmount(() => clearTimeout(redirectTimer))

const handleRegister = async () => {
  errors.value = {}

  if (!formData.value.username) {
    errors.value.username = t('authPages.common.usernameRequired')
    notification.error(t('authPages.common.pleaseEnterUsername'))
    return
  }

  if (!inRange(formData.value.username, limits.username)) {
    errors.value.username = t('authPages.register.usernameTooShort', limits.username)
    notification.error(t('authPages.register.invalidUsername'))
    return
  }

  if (!formData.value.email) {
    errors.value.email = t('authPages.register.emailRequired')
    notification.error(t('authPages.common.pleaseEnterEmail'))
    return
  }

  const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
  if (!emailRegex.test(formData.value.email)) {
    errors.value.email = t('authPages.register.invalidEmailFormat')
    notification.error(t('authPages.register.pleaseEnterValidEmail'))
    return
  }

  if (!formData.value.fullname?.trim()) {
    errors.value.fullname = t('authPages.register.fullNameRequired')
    notification.error(t('authPages.register.pleaseEnterFullName'))
    return
  }

  if (!inRange(formData.value.fullname.trim(), limits.fullname)) {
    errors.value.fullname = t('validation.length', limits.fullname)
    return
  }

  if (formData.value.phone?.trim()) {
    if (!matchesPhone(formData.value.phone.trim())) {
      errors.value.phone = t('authPages.register.invalidPhoneFormat')
      notification.error(t('authPages.register.pleaseEnterValidPhone'))
      return
    }
  }

  const passwordValidation = validatePassword(formData.value.password)
  if (!passwordValidation.valid) {
    errors.value.password = passwordValidation.error
    notification.error(passwordValidation.error)
    return
  }

  if (!formData.value.confirmPassword) {
    errors.value.confirmPassword = t('authPages.register.confirmPasswordRequired')
    notification.error(t('authPages.common.pleaseConfirmPassword'))
    return
  }

  if (formData.value.password !== formData.value.confirmPassword) {
    errors.value.confirmPassword = t('authPages.common.passwordsDoNotMatch')
    notification.error(t('authPages.register.passwordsMustMatch'))
    return
  }

  loading.value = true
  try {
    const result = await authStore.register(formData.value)
    notification.success(result?.message || t('authPages.register.success'))
    redirectTimer = setTimeout(() => {
      router.push('/login')
    }, 3000)
  } catch (error) {
    const message = errorMessage(error, t('authPages.register.failed'))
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

.auth-form {
  margin-bottom: 20px;
}

.btn-block {
  width: 100%;
  margin-top: 10px;
}

.auth-links {
  display: flex;
  flex-direction: column;
  gap: 10px;
  text-align: center;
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
