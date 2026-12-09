import { createPinia } from 'pinia'
import { sessionResetPlugin } from '@/shared/composables/useSessionReset.js'

export function createAppPinia() {
  const pinia = createPinia()
  pinia.use(sessionResetPlugin)
  return pinia
}
