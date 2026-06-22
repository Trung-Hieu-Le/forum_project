import api from './api'

export const authService = {
  login(credentials) {
    return api.post('/auth/login', credentials)
  },

  register(userData) {
    return api.post('/auth/register', userData)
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

  refreshToken(token) {
    return api.post('/auth/refresh-token', { token })
  },

  updateProfile(data) {
    return api.put('/auth/profile', data)
  }
}
