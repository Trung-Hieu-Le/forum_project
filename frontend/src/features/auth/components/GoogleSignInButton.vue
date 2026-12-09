<template>
  <div v-if="enabled" class="google-signin">
    <div class="divider">
      <span>{{ t('authPages.google.or') }}</span>
    </div>
    <!-- A plain link: the whole OAuth flow (state, PKCE, token validation) happens server-side. -->
    <a class="btn btn-block google-btn" href="/oauth2/authorization/google">{{
      t('authPages.google.continue')
    }}</a>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'

const { t } = useI18n()
const authStore = useAuthStore()
const enabled = ref(false)

onMounted(async () => {
  try {
    enabled.value = await authStore.isGoogleEnabled()
  } catch (error) {
    console.error('Could not load auth config:', error)
  }
})
</script>

<style scoped>
.divider {
  text-align: center;
  margin: 1rem 0;
  color: #888;
}
.google-btn {
  display: block;
  text-align: center;
  border: 1px solid #ccc;
  background: #fff;
  color: #333;
  text-decoration: none;
}
</style>
