<template>
  <div class="error-page">
    <div class="error-card">
      <p class="code">{{ statusCode }}</p>
      <h1>{{ title }}</h1>
      <p class="message">{{ message }}</p>
      <div class="actions">
        <router-link to="/home" class="btn btn-primary">{{ t('miscUi.error.goHome') }}</router-link>
        <router-link to="/threads" class="btn btn-secondary">{{
          t('miscUi.error.goThreads')
        }}</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
const route = useRoute()

const statusCode = computed(() => {
  const status = Number(route.params.statusCode || 404)
  return [403, 404, 500].includes(status) ? status : 404
})

const title = computed(() => t(`miscUi.error.e${statusCode.value}.title`))
const message = computed(() => t(`miscUi.error.e${statusCode.value}.message`))
</script>

<style scoped>
.error-page {
  min-height: 100vh;
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 24px;
  background: #f5f5f5;
}

.error-card {
  width: 100%;
  max-width: 560px;
  background: #fff;
  border-radius: 12px;
  padding: 32px 24px;
  text-align: center;
  box-shadow: 0 8px 30px rgba(0, 0, 0, 0.08);
}

.code {
  font-size: 56px;
  font-weight: 700;
  color: #1976d2;
  line-height: 1;
  margin-bottom: 8px;
}

h1 {
  font-size: 28px;
  margin-bottom: 12px;
  color: #222;
}

.message {
  color: #666;
  margin-bottom: 24px;
}

.actions {
  display: flex;
  gap: 12px;
  justify-content: center;
  flex-wrap: wrap;
}

.btn {
  text-decoration: none;
  border-radius: 6px;
  padding: 10px 16px;
  font-weight: 600;
}

.btn-primary {
  color: #fff;
  background: #1976d2;
}

.btn-secondary {
  color: #333;
  background: #e0e0e0;
}
</style>
