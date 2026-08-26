<template>
  <MainLayout>
    <div class="page">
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
  </MainLayout>
</template>

<script>
import { computed } from 'vue'
import { useAuthStore } from '../stores/auth'
import MainLayout from '../layout/MainLayout.vue'

export default {
  name: 'Admin',
  components: { MainLayout },
  setup() {
    const authStore = useAuthStore()
    const user = computed(() => authStore.currentUser)

    return { user }
  }
}
</script>

<style scoped>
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
