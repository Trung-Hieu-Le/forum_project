<template>
  <div class="auth-page">
    <div class="auth-container">
      <h1 class="auth-title">{{ t('authPages.verify.heading') }}</h1>

      <p v-if="status === 'loading'" class="status">{{ t('authPages.verify.verifying') }}</p>
      <p v-else-if="status === 'success'" class="status success">{{ message }}</p>
      <p v-else class="status error">{{ message }}</p>

      <div class="auth-links">
        <router-link v-if="status === 'error'" to="/resend-verification">{{
          t('authPages.common.resendVerification')
        }}</router-link>
        <router-link to="/login">{{ t('authPages.verify.goToLogin') }}</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { errorMessage } from '@/shared/api/errors.js'

const { t } = useI18n()
const authStore = useAuthStore()
const route = useRoute()
const router = useRouter()
const status = ref('loading')
const message = ref('')

onMounted(async () => {
  const token = route.query.token
  // Drop the token from the URL so it doesn't linger in history.
  router.replace({ path: route.path, query: {} })

  if (!token) {
    status.value = 'error'
    message.value = t('authPages.verify.missingToken')
    return
  }

  try {
    const response = await authStore.verifyEmail(token)
    message.value = response.message || t('authPages.verify.success')
    status.value = 'success'
  } catch (error) {
    message.value = errorMessage(error, t('authPages.verify.failed'))
    status.value = 'error'
  }
})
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

.status {
  text-align: center;
  margin-bottom: 20px;
}

.status.success {
  color: #28a745;
}

.status.error {
  color: #dc3545;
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
