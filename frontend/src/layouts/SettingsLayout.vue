<template>
  <div class="settings-page">
    <h1 class="page-title">{{ t('settings.title') }}</h1>
    <div class="settings-layout">
      <nav class="settings-nav">
        <router-link to="/settings/profile" class="nav-item" active-class="active">
          {{ t('nav.profile') }}
        </router-link>
        <router-link to="/settings/password" class="nav-item" active-class="active">
          {{ t('nav.password') }}
        </router-link>
        <router-link to="/settings/preferences" class="nav-item" active-class="active">
          {{ t('nav.preferences') }}
        </router-link>
      </nav>
      <section class="settings-content">
        <router-view />
      </section>
    </div>
  </div>
</template>

<script setup>
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
</script>

<style scoped>
.settings-page {
  padding: 8px 0 24px;
}

.page-title {
  margin: 0 0 24px;
  font-size: 28px;
}

.settings-layout {
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: 24px;
}

.settings-nav {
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

.settings-content {
  background: white;
  border: 1px solid #e0e0e0;
  border-radius: 8px;
  padding: 24px;
}

@media (max-width: 768px) {
  .settings-layout {
    grid-template-columns: 1fr;
  }
}
</style>
