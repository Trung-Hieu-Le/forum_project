<template>
  <div class="auth-card">
    <p>{{ message }}</p>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'

// The backend finished the Google flow, set the HttpOnly refresh cookie and redirected here.
// We only need to trade that cookie for an access token; nothing sensitive was in the URL.
const { t } = useI18n()
const router = useRouter()
const authStore = useAuthStore()
const message = ref(t('authPages.callback.signingIn'))

onMounted(async () => {
  await authStore.hydrate() // no-op when the router guard already did it
  if (authStore.isAuthenticated) {
    router.replace('/home')
  } else {
    message.value = t('authPages.callback.failed')
    router.replace({ path: '/login', query: { error: 'googleLogin.invalid' } })
  }
})
</script>
