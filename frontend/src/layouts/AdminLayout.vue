<template>
  <div class="admin-page">
    <h1 class="page-title">{{ t('admin.title') }}</h1>
    <div class="admin-layout">
      <nav class="admin-nav">
        <router-link to="/admin" class="nav-item" :class="{ active: $route.path === '/admin' }">
          {{ t('admin.dashboard') }}
        </router-link>
        <router-link to="/admin/moderation" class="nav-item" active-class="active">
          {{ t('admin.moderation') }}
        </router-link>
        <router-link to="/admin/topics" class="nav-item" active-class="active">
          {{ t('admin.topics') }}
        </router-link>
        <router-link
          v-if="authStore.isAdmin"
          to="/admin/users"
          class="nav-item"
          active-class="active"
        >
          {{ t('admin.users') }}
        </router-link>
      </nav>
      <section class="admin-content">
        <router-view />
      </section>
    </div>
  </div>
</template>

<script setup>
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'

const { t } = useI18n()
const authStore = useAuthStore()
</script>

<style scoped>
.admin-page {
  padding: 8px 0 24px;
}

.page-title {
  margin: 0 0 24px;
  font-size: 28px;
}

.admin-layout {
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: 24px;
}

.admin-nav {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.nav-item {
  padding: 12px 16px;
  border-radius: 8px;
  color: #333;
  text-decoration: none;
  background: white;
  border: 1px solid #e0e0e0;
}

.nav-item.active {
  background: #e8f0ff;
  border-color: #007bff;
  color: #007bff;
  font-weight: 600;
}

.admin-content {
  background: white;
  border: 1px solid #e0e0e0;
  border-radius: 8px;
  padding: 24px;
  min-height: 320px;
}

@media (max-width: 768px) {
  .admin-layout {
    grid-template-columns: 1fr;
  }
}
</style>
