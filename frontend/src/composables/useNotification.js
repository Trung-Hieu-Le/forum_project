import { ref } from 'vue'

const notifications = ref([])
let idCounter = 0

export function useNotification() {
  const show = (message, type = 'INFO', duration = null) => {
    const id = ++idCounter
    const defaultDuration = {
      'SUCCESS': 3000,
      'ERROR': 4000,
      'WARNING': 3500,
      'INFO': 3000,
      'UNKNOWN': 3000
    }

    notifications.value.push({
      id,
      message,
      type: type.toUpperCase(),
      timestamp: Date.now()
    })

    const timeout = duration || defaultDuration[type.toUpperCase()] || 3000
    setTimeout(() => remove(id), timeout)

    return id
  }

  const success = (message, duration) => show(message, 'SUCCESS', duration)
  const error = (message, duration) => show(message, 'ERROR', duration)
  const warning = (message, duration) => show(message, 'WARNING', duration)
  const info = (message, duration) => show(message, 'INFO', duration)

  const remove = (id) => {
    notifications.value = notifications.value.filter(n => n.id !== id)
  }

  const clear = () => {
    notifications.value = []
  }

  return {
    notifications,
    show,
    success,
    error,
    warning,
    info,
    remove,
    clear
  }
}
