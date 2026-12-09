<template>
  <div v-if="adminStore.loading && !adminStore.stats" class="loading">
    {{ t('common.loading') }}
  </div>
  <div v-else-if="adminStore.error" class="error">{{ adminStore.error }}</div>
  <div v-else>
    <h2>{{ t('admin.dashboardTitle') }}</h2>
    <div class="stats-grid">
      <div class="stat-card">
        <h3>{{ t('admin.stats.users') }}</h3>
        <p class="stat-number">{{ stats.totalUsers ?? 0 }}</p>
      </div>
      <div class="stat-card">
        <h3>{{ t('admin.stats.threads') }}</h3>
        <p class="stat-number">{{ stats.totalThreads ?? 0 }}</p>
      </div>
      <div class="stat-card">
        <h3>{{ t('admin.stats.activeThreads') }}</h3>
        <p class="stat-number">{{ stats.activeThreads ?? 0 }}</p>
      </div>
      <div class="stat-card">
        <h3>{{ t('admin.stats.comments') }}</h3>
        <p class="stat-number">{{ stats.totalComments ?? 0 }}</p>
      </div>
      <div class="stat-card">
        <h3>{{ t('admin.stats.hiddenComments') }}</h3>
        <p class="stat-number">{{ stats.hiddenComments ?? 0 }}</p>
      </div>
      <div class="stat-card">
        <h3>{{ t('admin.stats.topics') }}</h3>
        <p class="stat-number">{{ stats.totalTopics ?? 0 }}</p>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAdminStore } from '@/features/admin/store.js'

const { t } = useI18n()
const adminStore = useAdminStore()
const stats = computed(() => adminStore.stats || {})

onMounted(async () => {
  try {
    await adminStore.fetchDashboard()
  } catch (error) {
    console.error(error)
  }
})
</script>

<style scoped>
.stats-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 16px;
  margin-top: 20px;
}

.stat-card {
  background: #f8f9fa;
  border: 1px solid #e0e0e0;
  border-radius: 8px;
  padding: 20px;
  text-align: center;
}

.stat-card h3 {
  margin: 0 0 12px;
  font-size: 14px;
  color: #666;
}

.stat-number {
  margin: 0;
  font-size: 28px;
  font-weight: 700;
  color: #007bff;
}

.loading,
.error {
  padding: 20px;
}
</style>
