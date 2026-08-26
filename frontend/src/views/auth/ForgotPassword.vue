<template>
  <AuthLayout>
    <div class="auth-page">
      <div class="auth-container">
        <h1 class="auth-title">Forgot Password</h1>

        <form @submit.prevent="handleForgotPassword" class="auth-form">
        <div class="form-group">
          <label class="form-label">Email</label>
          <input 
            v-model="email" 
            type="email" 
            class="form-control"
            placeholder="Enter your email"
          />
        </div>

        <button type="submit" class="btn btn-primary btn-block" :disabled="loading">
          {{ loading ? 'Sending...' : 'Send Reset Link' }}
        </button>
      </form>

        <div class="auth-links">
          <router-link to="/login">Back to Login</router-link>
        </div>
      </div>
    </div>
  </AuthLayout>
</template>

<script>
import { ref } from 'vue'
import { authService } from '../../services/authService'
import { useNotification } from '../../composables/useNotification'
import AuthLayout from '../../layout/AuthLayout.vue'

export default {
  name: 'ForgotPassword',
  components: { AuthLayout },
  setup() {
    const email = ref('')
    const loading = ref(false)
    const notification = useNotification()

    const validateEmail = (emailValue) => {
      if (!emailValue) {
        return { valid: false, error: 'Email is required' }
      }
      const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
      if (!emailRegex.test(emailValue)) {
        return { valid: false, error: 'Please enter a valid email address' }
      }
      return { valid: true }
    }

    const handleForgotPassword = async () => {
      const validation = validateEmail(email.value)
      if (!validation.valid) {
        notification.error(validation.error)
        return
      }

      loading.value = true
      try {
        const response = await authService.forgotPassword(email.value)
        notification.success(response.data.message || 'If that email exists, reset instructions were sent.')
        email.value = ''
      } catch (error) {
        if (error.response?.status === 429) {
          notification.error('Too many reset requests. Please try again later.')
        } else {
          notification.error(error.response?.data?.message || 'If that email exists, reset instructions were sent.')
        }
      } finally {
        loading.value = false
      }
    }

    return {
      email,
      loading,
      handleForgotPassword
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

.btn-block {
  width: 100%;
  margin-top: 10px;
}

.auth-links {
  text-align: center;
  margin-top: 20px;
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
