import api from '@/shared/api/http.js'

export const settingService = {
  getSettings() {
    return api.get('/settings')
  },

  updateSettings(data) {
    return api.put('/settings', data)
  },

  uploadAvatar(file) {
    const formData = new FormData()
    formData.append('file', file)
    // Clear default application/json so browser sets multipart boundary
    return api.post('/files/avatar', formData, {
      transformRequest: [
        (data, headers) => {
          if (headers && typeof headers.set === 'function') {
            headers.set('Content-Type', undefined)
          } else if (headers) {
            delete headers['Content-Type']
            delete headers['content-type']
          }
          return data
        },
      ],
    })
  },
}
