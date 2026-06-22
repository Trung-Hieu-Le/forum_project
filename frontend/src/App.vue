<template>
  <div id="app">
    <router-view />
  </div>
</template>

<script>
import { useAuthStore } from './stores/auth'
import { useRouter } from 'vue-router'

export default {
  name: 'App',
  setup() {
    const authStore = useAuthStore()
    const router = useRouter()

    // On app startup, verify if stored token is still valid (but don't block rendering)
    const token = localStorage.getItem('token')
    if (token) {
      fetch('/api/auth/me', {
        method: 'GET',
        headers: {
          'Authorization': `Bearer ${token}`
        }
      })
        .then(response => {
          if (!response.ok) {
            throw new Error('Token invalid')
          }
          console.log('Token verified')
        })
        .catch(error => {
          console.warn('Token verification failed, clearing auth:', error)
          localStorage.removeItem('token')
          localStorage.removeItem('user')
          authStore.token = null
          authStore.user = null
          // If not on login page, redirect
          if (router.currentRoute.value.meta?.requiresAuth) {
            router.push('/login')
          }
        })
    }
  }
}
</script>

<style>
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

body {
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Oxygen, Ubuntu, Cantarell, sans-serif;
  line-height: 1.6;
  color: #333;
}

#app {
  min-height: 100vh;
  background: #f5f5f5;
}
</style>
