<template>
  <div ref="root" class="inbox-bell">
    <button
      class="bell-btn"
      type="button"
      :aria-label="t('miscUi.notifications.title')"
      @click="toggle"
    >
      🔔
      <span v-if="inboxStore.unreadCount > 0" class="badge">
        {{ inboxStore.unreadCount > 99 ? '99+' : inboxStore.unreadCount }}
      </span>
    </button>
    <div v-if="open" class="dropdown">
      <div class="dropdown-header">
        <strong>{{ t('miscUi.notifications.title') }}</strong>
        <button v-if="inboxStore.unreadCount > 0" type="button" class="mark-all" @click="markAll">
          {{ t('miscUi.notifications.markAllRead') }}
        </button>
      </div>
      <div v-if="inboxStore.loading" class="empty">{{ t('common.loading') }}</div>
      <div v-else-if="inboxStore.items.length === 0" class="empty">
        {{ t('miscUi.notifications.empty') }}
      </div>
      <ul v-else class="list">
        <li
          v-for="item in inboxStore.items"
          :key="item.id"
          :class="['item', { unread: !item.read }]"
          @click="openItem(item)"
        >
          <div class="item-message">{{ item.message }}</div>
          <div v-if="item.threadTitle" class="item-thread">{{ item.threadTitle }}</div>
          <div class="item-meta">{{ formatTime(item.createdAt) }}</div>
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useInboxStore } from '@/features/notifications/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { errorMessage } from '@/shared/api/errors.js'
import { formatDateTime as formatTime } from '@/shared/utils/format.js'

const { t } = useI18n()
const router = useRouter()
const inboxStore = useInboxStore()
const toast = useNotification()
const open = ref(false)
const root = ref(null)

const toggle = async () => {
  open.value = !open.value
  if (!open.value) return
  try {
    await inboxStore.fetchNotifications(0)
  } catch (error) {
    toast.error(errorMessage(error, t('miscUi.notifications.loadFailed')))
    open.value = false
  }
}

const markAll = async (event) => {
  event.stopPropagation()
  try {
    await inboxStore.markAllRead()
  } catch (error) {
    toast.error(errorMessage(error, t('miscUi.notifications.markAllFailed')))
  }
}

const openItem = async (item) => {
  try {
    if (!item.read) {
      await inboxStore.markRead(item.id)
    }
    open.value = false
    if (item.kind === 'ENABLE_REQUEST') {
      router.push({ path: '/admin/users', query: { keyword: item.actor?.username } })
    } else if (item.threadId) {
      router.push(`/thread/${item.threadId}`)
    }
  } catch (error) {
    toast.error(errorMessage(error, t('miscUi.notifications.updateFailed')))
  }
}

const onClickOutside = (event) => {
  if (root.value && !root.value.contains(event.target)) {
    open.value = false
  }
}

onMounted(() => {
  document.addEventListener('click', onClickOutside)
})

onUnmounted(() => {
  document.removeEventListener('click', onClickOutside)
})
</script>

<style scoped>
.inbox-bell {
  position: relative;
}

.bell-btn {
  position: relative;
  background: none;
  border: none;
  font-size: 20px;
  cursor: pointer;
  padding: 4px 8px;
}

.badge {
  position: absolute;
  top: -2px;
  right: 0;
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  border-radius: 8px;
  background: #dc3545;
  color: #fff;
  font-size: 10px;
  line-height: 16px;
  font-weight: 600;
}

.dropdown {
  position: absolute;
  top: 100%;
  right: 0;
  width: 320px;
  max-height: 420px;
  overflow: auto;
  background: #fff;
  border: 1px solid #e0e0e0;
  border-radius: 8px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.12);
  margin-top: 8px;
  z-index: 1100;
}

.dropdown-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 14px;
  border-bottom: 1px solid #eee;
}

.mark-all {
  background: none;
  border: none;
  color: #007bff;
  cursor: pointer;
  font-size: 12px;
}

.empty {
  padding: 20px;
  color: #888;
  text-align: center;
  font-size: 13px;
}

.list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.item {
  padding: 12px 14px;
  border-bottom: 1px solid #f0f0f0;
  cursor: pointer;
}

.item:hover {
  background: #f7f9fc;
}

.item.unread {
  background: #eef5ff;
}

.item-message {
  font-size: 13px;
  color: #222;
}

.item-thread {
  margin-top: 2px;
  font-size: 12px;
  color: #555;
  font-weight: 500;
}

.item-meta {
  margin-top: 4px;
  font-size: 11px;
  color: #888;
}
</style>
