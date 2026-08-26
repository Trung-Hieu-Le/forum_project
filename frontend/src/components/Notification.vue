<template>
  <div class="notification-container">
    <TransitionGroup name="notification-fade">
      <div
        v-for="notification in notifications"
        :key="notification.id"
        :class="['notification', `notification-${notification.type.toLowerCase()}`]"
        role="alert"
        :aria-live="notification.type === 'ERROR' ? 'assertive' : 'polite'"
      >
        <div class="notification-content">
          <span class="notification-icon">{{ getIcon(notification.type) }}</span>
          <span class="notification-message">{{ notification.message }}</span>
        </div>
        <button
          class="notification-close"
          @click="remove(notification.id)"
          :aria-label="`Close ${notification.type.toLowerCase()} notification`"
        >
          ✕
        </button>
      </div>
    </TransitionGroup>
  </div>
</template>

<script>
import { defineComponent } from 'vue'
import { useNotification } from '../composables/useNotification'

export default defineComponent({
  name: 'Notification',
  setup() {
    const { notifications, remove } = useNotification()

    const getIcon = (type) => {
      const icons = {
        'SUCCESS': '✓',
        'ERROR': '✕',
        'WARNING': '⚠',
        'INFO': 'ℹ',
        'UNKNOWN': '●'
      }
      return icons[type] || '●'
    }

    return {
      notifications,
      remove,
      getIcon
    }
  }
})
</script>

<style scoped>
.notification-container {
  position: fixed;
  top: 20px;
  right: 20px;
  z-index: 9999;
  display: flex;
  flex-direction: column;
  gap: 12px;
  pointer-events: none;
}

.notification {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  border-radius: 6px;
  min-width: 300px;
  max-width: 500px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
  font-size: 14px;
  pointer-events: auto;
  animation: slideIn 0.3s ease-out;
}

@media (max-width: 600px) {
  .notification {
    min-width: 100%;
    max-width: 100%;
    margin: 0 10px;
  }

  .notification-container {
    left: 10px;
    right: 10px;
    width: auto;
  }
}

.notification-success {
  background-color: #d4edda;
  color: #155724;
  border: 1px solid #c3e6cb;
}

.notification-error {
  background-color: #f8d7da;
  color: #721c24;
  border: 1px solid #f5c6cb;
}

.notification-warning {
  background-color: #fff3cd;
  color: #856404;
  border: 1px solid #ffeaa7;
}

.notification-info {
  background-color: #d1ecf1;
  color: #0c5460;
  border: 1px solid #bee5eb;
}

.notification-unknown {
  background-color: #e9ecef;
  color: #383d41;
  border: 1px solid #dee2e6;
}

.notification-content {
  display: flex;
  align-items: center;
  gap: 12px;
  flex: 1;
}

.notification-icon {
  font-weight: bold;
  font-size: 16px;
  flex-shrink: 0;
}

.notification-message {
  word-break: break-word;
  line-height: 1.4;
}

.notification-close {
  background: none;
  border: none;
  color: currentColor;
  cursor: pointer;
  font-size: 18px;
  padding: 0;
  margin-left: 12px;
  flex-shrink: 0;
  opacity: 0.7;
  transition: opacity 0.2s;
}

.notification-close:hover {
  opacity: 1;
}

@keyframes slideIn {
  from {
    transform: translateX(400px);
    opacity: 0;
  }
  to {
    transform: translateX(0);
    opacity: 1;
  }
}

.notification-fade-enter-active,
.notification-fade-leave-active {
  transition: all 0.3s ease;
}

.notification-fade-enter-from {
  transform: translateX(400px);
  opacity: 0;
}

.notification-fade-leave-to {
  transform: translateX(400px);
  opacity: 0;
}
</style>
