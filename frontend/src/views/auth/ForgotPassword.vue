<template>
  <div class="auth-page">
    <div class="auth-container">
      <h1 class="auth-title">Forgot Password</h1>
      
      <div v-if="message" :class="['alert', `alert-${messageType}`]">
        {{ message }}
      </div>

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
</template>

<script>
import { ref } from 'vue'
import { authService } from '../../services/authService'

export default {
  name: 'ForgotPassword',
  setup() {
    const email = ref('')
    const message = ref('')
    const messageType = ref('success')
    const loading = ref(false)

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
      message.value = ''

      // Client-side validation
      const validation = validateEmail(email.value)
      if (!validation.valid) {
        messageType.value = 'error'
        message.value = validation.error
        return
      }

      loading.value = true
      try {
        const response = await authService.forgotPassword(email.value)
        messageType.value = 'success'
        message.value = response.data.message || 'Check your email for reset instructions'
        email.value = ''
        // Security: Never display or log reset token in UI
        // Token is sent via secure email link (production) or can be copied from response data
      } catch (error) {
        messageType.value = 'error'
        const statusCode = error.response?.status
        if (statusCode === 404) {
          message.value = 'Email address not found'
        } else if (statusCode === 429) {
          message.value = 'Too many reset requests. Please try again later.'
        } else {
          message.value = error.response?.data?.message || 'Failed to send reset instructions'
        }
      } finally {
        loading.value = false
      }
    }

    return {
      email,
      message,
      messageType,
      loading,
      handleForgotPassword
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
