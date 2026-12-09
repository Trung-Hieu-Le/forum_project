<template>
  <div class="auth-page">
    <div class="auth-container">
      <h1 class="auth-title">{{ t('auth.loginTitle') }}</h1>

      <form class="auth-form" @submit.prevent="handleLogin">
        <div class="form-group">
          <label class="form-label">{{ t('auth.username') }}</label>
          <input
            v-model="credentials.username"
            type="text"
            class="form-control"
            :placeholder="t('authPages.common.enterUsername')"
          />
          <span v-if="errors.username" class="error-message">{{ errors.username }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">{{ t('auth.password') }}</label>
          <input
            v-model="credentials.password"
            type="password"
            class="form-control"
            :placeholder="t('authPages.common.enterPassword')"
          />
          <span v-if="errors.password" class="error-message">{{ errors.password }}</span>
        </div>

        <button type="submit" class="btn btn-primary btn-block" :disabled="loading">
          {{ loading ? t('auth.loggingIn') : t('nav.login') }}
        </button>
      </form>

      <GoogleSignInButton />

      <div class="auth-links">
        <router-link to="/forgot-password">{{ t('auth.forgotPassword') }}</router-link>
        <router-link v-if="showResend" to="/resend-verification">{{
          t('authPages.common.resendVerification')
        }}</router-link>
        <router-link to="/register">{{ t('auth.noAccount') }}</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { safeInternalPath } from '@/shared/utils/navigation.js'
import GoogleSignInButton from '@/features/auth/components/GoogleSignInButton.vue'
import { errorMessage } from '@/shared/api/errors.js'

const { t } = useI18n()
const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()
const notification = useNotification()

const credentials = ref({
  username: '',
  password: '',
})

const errors = ref({})
const loading = ref(false)
const showResend = ref(false)

// The Google flow ends with a redirect back here carrying an error key (never a token).
const GOOGLE_ERRORS = {
  'googleLogin.emailNotVerifiedLocally': 'authPages.login.googleEmailNotVerified',
  'auth.deleted': 'authPages.login.googleAccountDeleted',
}
onMounted(() => {
  const key = route.query.error
  if (key) {
    notification.error(t(GOOGLE_ERRORS[key] || 'authPages.login.googleFailed'))
  }
})

const handleLogin = async () => {
  errors.value = {}

  if (!credentials.value.username) {
    errors.value.username = t('authPages.common.usernameRequired')
    notification.error(t('authPages.common.pleaseEnterUsername'))
    return
  }

  if (!credentials.value.password) {
    errors.value.password = t('authPages.login.passwordRequired')
    notification.error(t('authPages.login.pleaseEnterPassword'))
    return
  }

  loading.value = true
  try {
    await authStore.login(credentials.value)
    notification.success(t('authPages.login.success'))
    router.push(safeInternalPath(route.query.redirect))
  } catch (error) {
    const statusCode = error.response?.status
    const message = errorMessage(error, t('authPages.login.failed'))

    if (statusCode === 403) {
      // Only unverified-email logins return 403 here.
      showResend.value = true
      notification.error(message)
    } else if (statusCode === 401) {
      notification.error(t('authPages.login.invalidCredentials'))
    } else if (statusCode === 429) {
      notification.error(t('authPages.login.tooManyAttempts'))
    } else if (statusCode === 500) {
      notification.error(t('authPages.login.serverError'))
    } else {
      notification.error(message)
    }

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
