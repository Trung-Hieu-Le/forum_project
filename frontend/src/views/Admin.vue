<template>
  <div class="page">
    <nav class="navbar">
      <div class="container navbar-content">
        <h1 class="navbar-brand">Forum - Admin</h1>
        <div class="navbar-user">
          <span>Admin: {{ user?.username }}</span>
          <router-link to="/home" class="btn btn-secondary">Back to Home</router-link>
          <button @click="handleLogout" class="btn btn-secondary">Logout</button>
        </div>
      </div>
    </nav>

    <div class="container content">
      <h1>Admin Dashboard</h1>
      
      <div class="card">
        <h2>Welcome, Administrator!</h2>
        <p>This is the admin dashboard placeholder.</p>
        <p>Only users with ADMIN role can access this page.</p>
      </div>

      <div class="stats-grid">
        <div class="stat-card">
          <h3>Total Users</h3>
          <p class="stat-number">0</p>
        </div>
        <div class="stat-card">
          <h3>Total Threads</h3>
          <p class="stat-number">0</p>
        </div>
        <div class="stat-card">
          <h3>Total Comments</h3>
          <p class="stat-number">0</p>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

export default {
  name: 'Admin',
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
  color: #dc3545;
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

.stats-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(250px, 1fr));
  gap: 20px;
  margin-top: 20px;
}

.stat-card {
  background: white;
  padding: 30px;
  border-radius: 8px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
  text-align: center;
}

.stat-card h3 {
  color: #666;
  font-size: 16px;
  margin-bottom: 15px;
}

.stat-number {
  font-size: 48px;
  font-weight: bold;
  color: #007bff;
  margin: 0;
}
</style>
