<template>
  <div class="auth-page">
    <div class="auth-container">
      <h1 class="auth-title">Reset Password</h1>
      
      <div v-if="message" :class="['alert', `alert-${messageType}`]">
        {{ message }}
      </div>

      <form @submit.prevent="handleResetPassword" class="auth-form">
        <div class="form-group">
          <label class="form-label">Reset Token *</label>
          <input 
            v-model="formData.token" 
            type="text" 
            class="form-control"
            placeholder="Enter reset token"
          />
          <span v-if="errors.token" class="error-message">{{ errors.token }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">New Password *</label>
          <input 
            v-model="formData.newPassword" 
            type="password" 
            class="form-control"
            placeholder="Enter new password"
          />
          <span v-if="errors.newPassword" class="error-message">{{ errors.newPassword }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">Confirm Password *</label>
          <input 
            v-model="formData.confirmPassword" 
            type="password" 
            class="form-control"
            placeholder="Confirm new password"
          />
          <span v-if="errors.confirmPassword" class="error-message">{{ errors.confirmPassword }}</span>
        </div>

        <button type="submit" class="btn btn-primary btn-block" :disabled="loading">
          {{ loading ? 'Resetting...' : 'Reset Password' }}
        </button>
      </form>

      <div class="auth-links">
        <router-link to="/login">Back to Login</router-link>
      </div>
    </div>
  </div>
</template>

<script>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authService } from '../../services/authService'

export default {
  name: 'ResetPassword',
  setup() {
    const route = useRoute()
    const router = useRouter()
    
    const formData = ref({
      token: '',
      newPassword: '',
      confirmPassword: ''
    })
    
    const errors = ref({})
    const message = ref('')
    const messageType = ref('success')
    const loading = ref(false)

    const validateToken = (token) => {
      if (!token) {
        return { valid: false, error: 'Token is required' }
      }
      // Validate token format: alphanumeric, hyphen, underscore only
      const tokenRegex = /^[a-zA-Z0-9_-]+$/
      if (!tokenRegex.test(token)) {
        return { valid: false, error: 'Invalid token format' }
      }
      // Validate token length (reasonable bounds)
      if (token.length > 500) {
        return { valid: false, error: 'Token is too long' }
      }
      return { valid: true }
    }

    onMounted(() => {
      // Lấy token từ query params nếu có
      if (route.query.token) {
        const validation = validateToken(route.query.token)
        if (validation.valid) {
          formData.value.token = route.query.token
        } else {
          errors.value.token = validation.error
          messageType.value = 'error'
          message.value = validation.error
        }
      }
    })

    const handleResetPassword = async () => {
      errors.value = {}
      message.value = ''

      // Client-side validation
      if (!formData.value.token) {
        errors.value.token = 'Token is required'
        messageType.value = 'error'
        message.value = 'Please provide a reset token'
        return
      }
      const tokenValidation = validateToken(formData.value.token)
      if (!tokenValidation.valid) {
        errors.value.token = tokenValidation.error
        messageType.value = 'error'
        message.value = tokenValidation.error
        return
      }

      if (!formData.value.newPassword) {
        errors.value.newPassword = 'New password is required'
        messageType.value = 'error'
        message.value = 'Please enter a new password'
        return
      }
      if (formData.value.newPassword.length < 6) {
        errors.value.newPassword = 'Password must be at least 6 characters'
        messageType.value = 'error'
        message.value = 'Password must be at least 6 characters'
        return
      }

      if (!formData.value.confirmPassword) {
        errors.value.confirmPassword = 'Please confirm your password'
        messageType.value = 'error'
        message.value = 'Please confirm your password'
        return
      }
      if (formData.value.newPassword !== formData.value.confirmPassword) {
        errors.value.confirmPassword = 'Passwords do not match'
        messageType.value = 'error'
        message.value = 'Passwords do not match'
        return
      }

      loading.value = true
      try {
        const response = await authService.resetPassword(formData.value)
        messageType.value = 'success'
        message.value = response.data.message || 'Password reset successfully'

        setTimeout(() => {
          router.push('/login')
        }, 2000)
      } catch (error) {
        messageType.value = 'error'
        message.value = error.response?.data?.message || 'Failed to reset password'
        errors.value = error.response?.data?.data || {}
      } finally {
        loading.value = false
      }
    }

    return {
      formData,
      errors,
      message,
      messageType,
      loading,
      handleResetPassword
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
