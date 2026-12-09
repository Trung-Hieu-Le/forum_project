import { onUnmounted, watch } from 'vue'
import { useAuthStore } from '@/features/auth/store.js'
import { useInboxStore } from '@/features/notifications/store.js'
import { coordinator } from '@/shared/api/http.js'
import { isExpired } from '@/shared/utils/jwt.js'
import { connectInboxSocket, disconnectInboxSocket } from '@/shared/api/wsClient.js'

/**
 * Keeps the inbox WebSocket in step with the session: connects with the current access token,
 * reconnects when it is refreshed, disconnects on logout. Call once from the authenticated layout.
 */
export function useInboxSocket() {
  const authStore = useAuthStore()
  const inboxStore = useInboxStore()

  // A reconnect after the server dropped an expired socket must not reuse the expired token.
  const freshToken = async () => {
    if (isExpired(authStore.token)) {
      try {
        await coordinator.refresh()
      } catch {
        return null
      }
    }
    return authStore.token
  }

  watch(
    () => authStore.token,
    (token) => {
      if (!token) {
        disconnectInboxSocket()
        return
      }
      connectInboxSocket(token, {
        getToken: freshToken,
        onMessage: (payload) => inboxStore.prependFromSocket(payload),
        onConnected: () =>
          inboxStore.fetchUnreadCount().catch((error) => {
            console.error('Failed to load unread count', error)
          }),
      })
    },
    { immediate: true }
  )

  onUnmounted(disconnectInboxSocket)
}
