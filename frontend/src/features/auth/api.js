import api from '@/shared/api/http.js'

export const authService = {
  login(credentials) {
    return api.post('/auth/login', credentials)
  },

  register(userData) {
    return api.post('/auth/register', userData)
  },

  getPublicConfig() {
    return api.get('/auth/config')
  },

  verifyEmail(token) {
    return api.post('/auth/verify-email', { token })
  },

  resendVerification(email) {
    return api.post('/auth/resend-verification', { email })
  },

  logout() {
    return api.post('/auth/logout')
  },

  getCurrentUser() {
    return api.get('/auth/me')
  },

  forgotPassword(email) {
    return api.post('/auth/forgot-password', { email })
  },

  resetPassword(data) {
    return api.post('/auth/reset-password', data)
  },

  changePassword(data) {
    return api.post('/auth/change-password', data)
  },

  updateProfile(data) {
    return api.put('/auth/profile', data)
  },

  disableAccount() {
    return api.post('/me/disable')
  },

  enableAccount() {
    return api.post('/me/enable')
  },

  requestEnable() {
    return api.post('/me/enable-request')
  },
}
