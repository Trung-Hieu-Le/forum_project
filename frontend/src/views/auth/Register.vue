<template>
  <AuthLayout>
    <div class="auth-page">
      <div class="auth-container">
        <h1 class="auth-title">Register</h1>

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
          <label class="form-label">Full Name *</label>
          <input 
            v-model="formData.fullname" 
            type="text" 
            class="form-control"
            placeholder="Enter full name"
          />
          <span v-if="errors.fullname" class="error-message">{{ errors.fullname }}</span>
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
  </AuthLayout>
</template>

<script>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../../stores/auth'
import { useNotification } from '../../composables/useNotification'
import AuthLayout from '../../layout/AuthLayout.vue'
import { validatePassword } from '../../utils/password'

export default {
  name: 'Register',
  components: { AuthLayout },
  setup() {
    const router = useRouter()
    const authStore = useAuthStore()
    const notification = useNotification()

    const formData = ref({
      username: '',
      email: '',
      fullname: '',
      phone: '',
      password: '',
      confirmPassword: ''
    })

    const errors = ref({})
    const loading = ref(false)

    const handleRegister = async () => {
      errors.value = {}

      if (!formData.value.username) {
        errors.value.username = 'Username is required'
        notification.error('Please enter your username')
        return
      }

      if (formData.value.username.length < 3) {
        errors.value.username = 'Username must be at least 3 characters'
        notification.error('Invalid username')
        return
      }

      if (!formData.value.email) {
        errors.value.email = 'Email is required'
        notification.error('Please enter your email')
        return
      }

      const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
      if (!emailRegex.test(formData.value.email)) {
        errors.value.email = 'Invalid email format'
        notification.error('Please enter a valid email')
        return
      }

      if (!formData.value.fullname?.trim()) {
        errors.value.fullname = 'Full name is required'
        notification.error('Please enter your full name')
        return
      }

      if (formData.value.phone?.trim()) {
        const phoneRegex = /^[+]?[0-9]{7,15}$/
        if (!phoneRegex.test(formData.value.phone.trim())) {
          errors.value.phone = 'Invalid phone number format'
          notification.error('Please enter a valid phone number')
          return
        }
      }

      const passwordValidation = validatePassword(formData.value.password)
      if (!passwordValidation.valid) {
        errors.value.password = passwordValidation.error
        notification.error(passwordValidation.error)
        return
      }

      if (!formData.value.confirmPassword) {
        errors.value.confirmPassword = 'Confirm password is required'
        notification.error('Please confirm your password')
        return
      }

      if (formData.value.password !== formData.value.confirmPassword) {
        errors.value.confirmPassword = 'Passwords do not match'
        notification.error('Passwords must match')
        return
      }

      loading.value = true
      try {
        await authStore.register(formData.value)
        notification.success('Registration successful! Redirecting to login...')
        setTimeout(() => {
          router.push('/login')
        }, 2000)
      } catch (error) {
        const message = error.response?.data?.message || 'Registration failed'
        notification.error(message)
        errors.value = error.response?.data?.data || {}
      } finally {
        loading.value = false
      }
    }

    return {
      formData,
      errors,
      loading,
      handleRegister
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
