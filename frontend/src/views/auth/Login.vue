<template>
  <div class="auth-page">
    <div class="auth-container">
      <h1 class="auth-title">Login</h1>
      
      <div v-if="message" :class="['alert', `alert-${messageType}`]">
        {{ message }}
      </div>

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
</template>

<script>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../../stores/auth'

export default {
  name: 'Login',
  setup() {
    const router = useRouter()
    const authStore = useAuthStore()
    
    const credentials = ref({
      username: '',
      password: ''
    })
    
    const errors = ref({})
    const message = ref('')
    const messageType = ref('success')
    const loading = ref(false)

    const handleLogin = async () => {
      errors.value = {}
      message.value = ''

      // Client-side validation
      if (!credentials.value.username) {
        errors.value.username = 'Username is required'
        messageType.value = 'error'
        message.value = 'Please enter your username'
        return
      }

      if (!credentials.value.password) {
        errors.value.password = 'Password is required'
        messageType.value = 'error'
        message.value = 'Please enter your password'
        return
      }

      if (credentials.value.password.length < 3) {
        errors.value.password = 'Password must be at least 3 characters'
        messageType.value = 'error'
        message.value = 'Invalid password'
        return
      }

      loading.value = true
      try {
        await authStore.login(credentials.value)
        router.push('/home')
      } catch (error) {
        messageType.value = 'error'
        // Map error messages to user-friendly text
        const statusCode = error.response?.status
        if (statusCode === 401) {
          message.value = 'Invalid username or password'
        } else if (statusCode === 429) {
          message.value = 'Too many login attempts. Please try again later.'
        } else if (statusCode === 500) {
          message.value = 'Server error. Please try again later.'
        } else {
          message.value = error.response?.data?.message || 'Login failed'
        }
        errors.value = error.response?.data?.data || {}
      } finally {
        loading.value = false
      }
    }

    return {
      credentials,
      errors,
      message,
      messageType,
      loading,
      handleLogin
    }
  }
}
</script>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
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
