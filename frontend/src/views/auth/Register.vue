<template>
  <div class="auth-page">
    <div class="auth-container">
      <h1 class="auth-title">Register</h1>
      
      <div v-if="message" :class="['alert', `alert-${messageType}`]">
        {{ message }}
      </div>

      <form @submit.prevent="handleRegister" class="auth-form">
        <div class="form-group">
          <label class="form-label">Username *</label>
          <input 
            v-model="formData.username" 
            type="text" 
            class="form-control"
            placeholder="Enter username"
          />
          <span v-if="errors.username" class="error-message">{{ errors.username }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">Email *</label>
          <input 
            v-model="formData.email" 
            type="email" 
            class="form-control"
            placeholder="Enter email"
          />
          <span v-if="errors.email" class="error-message">{{ errors.email }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">Full Name</label>
          <input 
            v-model="formData.fullname" 
            type="text" 
            class="form-control"
            placeholder="Enter full name"
          />
        </div>

        <div class="form-group">
          <label class="form-label">Phone</label>
          <input 
            v-model="formData.phone" 
            type="text" 
            class="form-control"
            placeholder="Enter phone number"
          />
          <span v-if="errors.phone" class="error-message">{{ errors.phone }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">Password *</label>
          <input 
            v-model="formData.password" 
            type="password" 
            class="form-control"
            placeholder="Enter password"
          />
          <span v-if="errors.password" class="error-message">{{ errors.password }}</span>
        </div>

        <div class="form-group">
          <label class="form-label">Confirm Password *</label>
          <input 
            v-model="formData.confirmPassword" 
            type="password" 
            class="form-control"
            placeholder="Confirm password"
          />
          <span v-if="errors.confirmPassword" class="error-message">{{ errors.confirmPassword }}</span>
        </div>

        <button type="submit" class="btn btn-primary btn-block" :disabled="loading">
          {{ loading ? 'Registering...' : 'Register' }}
        </button>
      </form>

      <div class="auth-links">
        <router-link to="/login">Already have an account? Login</router-link>
      </div>
    </div>
  </div>
</template>

<script>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../../stores/auth'

export default {
  name: 'Register',
  setup() {
    const router = useRouter()
    const authStore = useAuthStore()
    
    const formData = ref({
      username: '',
      email: '',
      fullname: '',
      phone: '',
      password: '',
      confirmPassword: ''
    })
    
    const errors = ref({})
    const message = ref('')
    const messageType = ref('success')
    const loading = ref(false)

    const handleRegister = async () => {
      errors.value = {}
      message.value = ''

      // Client-side validation
      if (!formData.value.username) {
        errors.value.username = 'Username is required'
        messageType.value = 'error'
        message.value = 'Please enter your username'
        return
      }

      if (formData.value.username.length < 3) {
        errors.value.username = 'Username must be at least 3 characters'
        messageType.value = 'error'
        message.value = 'Invalid username'
        return
      }

      if (!formData.value.email) {
        errors.value.email = 'Email is required'
        messageType.value = 'error'
        message.value = 'Please enter your email'
        return
      }

      const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
      if (!emailRegex.test(formData.value.email)) {
        errors.value.email = 'Invalid email format'
        messageType.value = 'error'
        message.value = 'Please enter a valid email'
        return
      }

      if (!formData.value.password) {
        errors.value.password = 'Password is required'
        messageType.value = 'error'
        message.value = 'Please enter your password'
        return
      }

      if (formData.value.password.length < 8) {
        errors.value.password = 'Password must be at least 8 characters'
        messageType.value = 'error'
        message.value = 'Invalid password'
        return
      }

      const passwordRegex = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)/
      if (!passwordRegex.test(formData.value.password)) {
        errors.value.password = 'Password must contain uppercase, lowercase, and digit'
        messageType.value = 'error'
        message.value = 'Invalid password complexity'
        return
      }

      if (!formData.value.confirmPassword) {
        errors.value.confirmPassword = 'Confirm password is required'
        messageType.value = 'error'
        message.value = 'Please confirm your password'
        return
      }

      if (formData.value.password !== formData.value.confirmPassword) {
        errors.value.confirmPassword = 'Passwords do not match'
        messageType.value = 'error'
        message.value = 'Passwords must match'
        return
      }

      loading.value = true
      try {
        await authStore.register(formData.value)
        messageType.value = 'success'
        message.value = 'Registration successful! Please login.'
        setTimeout(() => {
          router.push('/login')
        }, 2000)
      } catch (error) {
        messageType.value = 'error'
        message.value = error.response?.data?.message || 'Registration failed'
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
      handleRegister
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
