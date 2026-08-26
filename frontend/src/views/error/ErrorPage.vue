<template>
  <div class="error-page">
    <div class="error-card">
      <p class="code">{{ statusCode }}</p>
      <h1>{{ title }}</h1>
      <p class="message">{{ message }}</p>
      <div class="actions">
        <router-link to="/home" class="btn btn-primary">Go to Home</router-link>
        <router-link to="/threads" class="btn btn-secondary">Go to Threads</router-link>
      </div>
    </div>
  </div>
</template>

<script>
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const ERROR_CONTENT = {
  403: {
    title: 'Access denied',
    message: 'You do not have permission to access this page.'
  },
  404: {
    title: 'Page not found',
    message: 'The page you are looking for does not exist or has been moved.'
  },
  500: {
    title: 'Internal server error',
    message: 'Something went wrong on the server. Please try again later.'
  }
}

export default {
  name: 'ErrorPage',
  setup() {
    const route = useRoute()

    const statusCode = computed(() => {
      const status = Number(route.params.statusCode || 404)
      return [403, 404, 500].includes(status) ? status : 404
    })

    const title = computed(() => ERROR_CONTENT[statusCode.value].title)
    const message = computed(() => ERROR_CONTENT[statusCode.value].message)

    return {
      statusCode,
      title,
      message
    }
  }
}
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
