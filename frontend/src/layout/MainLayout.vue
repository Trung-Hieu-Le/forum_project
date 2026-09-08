<template>
  <div class="main-layout">
    <header class="main-header">
      <div class="header-content">
        <router-link to="/" class="logo">Forum</router-link>
        <div class="header-actions">
          <div class="language-selector">
            <button
              class="settings-icon"
              @click="toggleSettings"
              aria-label="Settings"
            >
              ⚙️
            </button>
            <div v-if="showSettings" class="settings-dropdown">
              <button
                v-for="lang in languages"
                :key="lang.code"
                :class="['lang-option', { active: currentLanguage === lang.code }]"
                @click="selectLanguage(lang.code)"
              >
                {{ lang.name }}
              </button>
            </div>
          </div>
          <nav class="header-nav">
            <NotificationBell />
            <span class="user-info">{{ authStore.user?.username }}</span>
            <button @click="handleLogout" class="logout-btn">Logout</button>
          </nav>
        </div>
      </div>
    </header>
    <main class="main-content">
      <slot />
    </main>
  </div>
</template>

<script>
import { ref, computed, watch, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '../stores/auth'
import { useInboxStore } from '../stores/inbox'
import { useNotification } from '../composables/useNotification'
import { connectInboxSocket, disconnectInboxSocket } from '../services/wsClient'
import NotificationBell from '../components/Notification/NotificationBell.vue'

export default {
  name: 'MainLayout',
  components: { NotificationBell },
  setup() {
    const router = useRouter()
    const { locale } = useI18n()
    const authStore = useAuthStore()
    const inboxStore = useInboxStore()
    const notification = useNotification()

    const showSettings = ref(false)
    const languages = [
      { code: 'en', name: 'English' },
      { code: 'vi', name: 'Tiếng Việt' },
      { code: 'ja', name: '日本語' }
    ]

    const currentLanguage = computed(() => locale.value)

    const toggleSettings = () => {
      showSettings.value = !showSettings.value
    }

    const selectLanguage = (code) => {
      locale.value = code
      localStorage.setItem('language', code)
      showSettings.value = false
    }

    const handleLogout = async () => {
      connectedToken = null
      disconnectInboxSocket()
      inboxStore.reset()
      await authStore.logout()
      notification.success('Logged out successfully')
      router.push('/login')
    }

    const refreshUnreadCount = async () => {
      try {
        await inboxStore.fetchUnreadCount()
      } catch (error) {
        console.error('Failed to load unread count', error)
      }
    }

    const connectInbox = (token) => {
      if (!token) {
        disconnectInboxSocket()
        inboxStore.reset()
        return
      }
      connectInboxSocket(token, {
        onMessage: (payload) => {
          inboxStore.prependFromSocket(payload)
        },
        onConnected: () => {
          refreshUnreadCount()
        }
      })
    }

    let connectedToken = null

    const syncInboxConnection = () => {
      const token = authStore.token
      if (token === connectedToken) {
        return
      }
      connectedToken = token
      connectInbox(token)
    }

    const handleClickOutside = (event) => {
      const selector = document.querySelector('.language-selector')
      if (selector && !selector.contains(event.target)) {
        showSettings.value = false
      }
    }

    onMounted(() => {
      document.addEventListener('click', handleClickOutside)
      syncInboxConnection()
    })

    onUnmounted(() => {
      document.removeEventListener('click', handleClickOutside)
      connectedToken = null
      disconnectInboxSocket()
    })

    watch(
      () => authStore.token,
      () => {
        syncInboxConnection()
      }
    )

    return {
      showSettings,
      toggleSettings,
      selectLanguage,
      currentLanguage,
      languages,
      authStore,
      handleLogout
    }
  }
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

.language-selector {
  position: relative;
}

.settings-icon {
  background: none;
  border: none;
  font-size: 24px;
  cursor: pointer;
  padding: 0;
  transition: opacity 0.2s;
}

.settings-icon:hover {
  opacity: 0.7;
}

.settings-dropdown {
  position: absolute;
  top: 100%;
  right: 0;
  background: white;
  border: 1px solid #e0e0e0;
  border-radius: 6px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
  margin-top: 8px;
  min-width: 150px;
  z-index: 1001;
}

.lang-option {
  display: block;
  width: 100%;
  padding: 12px 16px;
  background: none;
  border: none;
  text-align: left;
  cursor: pointer;
  transition: background-color 0.2s;
}

.lang-option:hover {
  background-color: #f5f5f5;
}

.lang-option.active {
  background-color: #e8f0ff;
  color: #007bff;
  font-weight: 500;
}

.header-nav {
  display: flex;
  align-items: center;
  gap: 16px;
}

.user-info {
  font-size: 14px;
  color: #666;
  font-weight: 500;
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
