<template>
  <div class="main-layout">
    <header class="main-header">
      <div class="header-content">
        <router-link to="/" class="logo">Forum</router-link>
        <div class="header-actions">
          <LanguageSelector />
          <nav class="header-nav">
            <NotificationBell />
            <router-link to="/following" class="nav-link">{{ t('follow.nav') }}</router-link>
            <router-link v-if="authStore.isStaff" to="/admin" class="nav-link">
              {{ t('admin.nav') }}
            </router-link>
            <router-link
              v-if="authStore.user"
              :to="`/users/${authStore.user.id}`"
              class="user-info"
            >
              <img
                v-if="authStore.user?.avatar"
                :src="authStore.user.avatar"
                alt=""
                class="user-avatar"
              />
              <span>{{ authStore.user?.username }}</span>
            </router-link>
            <button class="logout-btn" @click="handleLogout">{{ t('nav.logout') }}</button>
          </nav>
        </div>
      </div>
    </header>
    <DisabledBanner />
    <main class="main-content">
      <router-view />
    </main>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useInboxSocket } from '@/features/notifications/useInboxSocket.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import NotificationBell from '@/features/notifications/components/NotificationBell.vue'
import DisabledBanner from '@/features/auth/components/DisabledBanner.vue'
import LanguageSelector from '@/features/settings/components/LanguageSelector.vue'

const router = useRouter()
const { t } = useI18n()
const authStore = useAuthStore()
const notification = useNotification()

useInboxSocket()

const handleLogout = async () => {
  await authStore.logout()
  notification.success(t('auth.logoutSuccess'))
  router.push('/login')
}
</script>

<style scoped>
.main-layout {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background: #f5f5f5;
}

.main-header {
  background: white;
  border-bottom: 1px solid #e0e0e0;
  position: sticky;
  top: 0;
  z-index: 1000;
}

.header-content {
  max-width: 1200px;
  margin: 0 auto;
  padding: 16px 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.logo {
  font-size: 24px;
  font-weight: bold;
  color: #007bff;
  text-decoration: none;
  transition: color 0.2s;
}

.logo:hover {
  color: #0056b3;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 24px;
}

.header-nav {
  display: flex;
  align-items: center;
  gap: 16px;
}

.nav-link {
  color: #333;
  text-decoration: none;
  font-weight: 500;
}

.nav-link:hover {
  color: #007bff;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  color: #666;
  font-weight: 500;
  text-decoration: none;
}

.user-info:hover {
  color: #007bff;
}

.user-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  object-fit: cover;
}

.logout-btn {
  background: #dc3545;
  color: white;
  border: none;
  padding: 8px 16px;
  border-radius: 4px;
  cursor: pointer;
  transition: background-color 0.2s;
}

.logout-btn:hover {
  background-color: #c82333;
}

.main-content {
  flex: 1;
  max-width: 1200px;
  margin: 0 auto;
  width: 100%;
  padding: 20px;
}

@media (max-width: 600px) {
  .header-content {
    flex-direction: column;
    gap: 12px;
  }

  .header-actions {
    width: 100%;
    justify-content: space-between;
  }

  .logo {
    width: 100%;
    text-align: center;
  }

  .header-nav {
    flex-direction: column;
    gap: 12px;
    width: 100%;
  }

  .logout-btn {
    width: 100%;
  }
}
</style>
