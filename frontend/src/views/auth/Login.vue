<template>
  <AuthLayout>
    <div class="auth-page">
      <div class="auth-container">
        <h1 class="auth-title">Login</h1>

        <form @submit.prevent="handleLogin" class="auth-form">
        <div class="form-group">
          <label class="form-label">Username</label>
          <input 
            v-model="credentials.username" 
            type="text" 
            class="form-control"
            placeholder="Enter username"
          />
          <span v-if="errors.username" class="error-message">{{ errors.username }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">Password</label>
          <input 
            v-model="credentials.password" 
            type="password" 
            class="form-control"
            placeholder="Enter password"
          />
          <span v-if="errors.password" class="error-message">{{ errors.password }}</span>
        </div>

        <button type="submit" class="btn btn-primary btn-block" :disabled="loading">
          {{ loading ? 'Logging in...' : 'Login' }}
        </button>
      </form>

        <div class="auth-links">
          <router-link to="/forgot-password">Forgot Password?</router-link>
          <router-link to="/register">Don't have an account? Register</router-link>
        </div>
      </div>
    </div>
  </AuthLayout>
</template>

<script>
import { ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useAuthStore } from '../../stores/auth'
import { useNotification } from '../../composables/useNotification'
import { safeInternalPath } from '../../utils/navigation'
import AuthLayout from '../../layout/AuthLayout.vue'

export default {
  name: 'Login',
  components: { AuthLayout },
  setup() {
    const router = useRouter()
    const route = useRoute()
    const authStore = useAuthStore()
    const notification = useNotification()

    const credentials = ref({
      username: '',
      password: ''
    })

    const errors = ref({})
    const loading = ref(false)

    const handleLogin = async () => {
      errors.value = {}

      if (!credentials.value.username) {
        errors.value.username = 'Username is required'
        notification.error('Please enter your username')
        return
      }

      if (!credentials.value.password) {
        errors.value.password = 'Password is required'
        notification.error('Please enter your password')
        return
      }

      loading.value = true
      try {
        await authStore.login(credentials.value)
        notification.success('Login successful!')
        router.push(safeInternalPath(route.query.redirect))
      } catch (error) {
        const statusCode = error.response?.status
        const message = error.response?.data?.message || 'Login failed'

        if (statusCode === 401) {
          notification.error('Invalid username or password')
        } else if (statusCode === 429) {
          notification.error('Too many login attempts. Please try again later.')
        } else if (statusCode === 500) {
          notification.error('Server error. Please try again later.')
        } else {
          notification.error(message)
        }

        errors.value = error.response?.data?.data || {}
      } finally {
        loading.value = false
      }
    }

    return {
      credentials,
      errors,
      loading,
      handleLogin
    }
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
