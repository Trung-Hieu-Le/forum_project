<template>
  <div class="auth-layout">
    <header class="auth-header">
      <div class="header-content">
        <router-link to="/" class="logo">Forum</router-link>
        <div class="header-actions">
          <LanguageSelector />
          <nav class="auth-nav">
            <router-link v-if="!isAuthenticated" to="/login" class="nav-link">
              {{ t('nav.login') }}
            </router-link>
            <router-link v-if="!isAuthenticated" to="/register" class="nav-link">
              {{ t('nav.register') }}
            </router-link>
          </nav>
        </div>
      </div>
    </header>
    <router-view />
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import LanguageSelector from '@/features/settings/components/LanguageSelector.vue'

const { t } = useI18n()
const authStore = useAuthStore()
const isAuthenticated = computed(() => authStore.isAuthenticated)
</script>

<style scoped>
.auth-layout {
  min-height: 100vh;
  background: #f5f5f5;
}

.auth-header {
  background: white;
  border-bottom: 1px solid #e0e0e0;
}

.header-content {
  max-width: 1200px;
  margin: 0 auto;
  padding: 16px 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.logo {
  font-size: 24px;
  font-weight: bold;
  color: #007bff;
  text-decoration: none;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 24px;
}

.auth-nav {
  display: flex;
  gap: 16px;
}

.nav-link {
  color: #007bff;
  text-decoration: none;
  font-weight: 500;
}

.nav-link:hover {
  text-decoration: underline;
}
</style>
