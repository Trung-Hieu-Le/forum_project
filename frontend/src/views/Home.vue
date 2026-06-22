<template>
  <div class="page">
    <nav class="navbar">
      <div class="container navbar-content">
        <h1 class="navbar-brand">Forum</h1>
        <div class="navbar-user">
          <span>Welcome, {{ user?.username }}</span>
          <button @click="handleLogout" class="btn btn-secondary">Logout</button>
        </div>
      </div>
    </nav>

    <div class="container content">
      <h1>Home Page</h1>
      <div class="card">
        <h2>User Information</h2>
        <p><strong>Username:</strong> {{ user?.username }}</p>
        <p><strong>Email:</strong> {{ user?.email }}</p>
        <p><strong>Full Name:</strong> {{ user?.fullname || 'N/A' }}</p>
        <p><strong>Role:</strong> {{ user?.role }}</p>
      </div>

      <div v-if="user?.role === 'ADMIN'" class="card">
        <h2>Admin Access</h2>
        <p>You have admin privileges!</p>
        <router-link to="/admin" class="btn btn-primary">Go to Admin Dashboard</router-link>
      </div>
    </div>
  </div>
</template>

<script>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

export default {
  name: 'Home',
  setup() {
    const router = useRouter()
    const authStore = useAuthStore()
    
    const user = computed(() => authStore.currentUser)

    const handleLogout = async () => {
      await authStore.logout()
      router.push('/login')
    }

    return {
      user,
      handleLogout
    }
  }
}
</script>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f5f5;
}

.navbar {
  background: white;
  padding: 15px 0;
  box-shadow: 0 2px 4px rgba(0, 0, 0, 0.1);
  margin-bottom: 30px;
}

.navbar-content {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.navbar-brand {
  font-size: 24px;
  font-weight: bold;
  color: #007bff;
  margin: 0;
}

.navbar-user {
  display: flex;
  align-items: center;
  gap: 15px;
}

.content {
  padding: 20px 0;
}

.card {
  background: white;
  padding: 30px;
  border-radius: 8px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
  margin-bottom: 20px;
}

.card h2 {
  margin-bottom: 20px;
  color: #333;
}

.card p {
  margin: 10px 0;
  color: #666;
}
</style>
