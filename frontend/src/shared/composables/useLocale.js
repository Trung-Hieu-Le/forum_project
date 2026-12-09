import { computed } from 'vue'
import { useAuthStore } from '@/features/auth/store.js'
import { useSettingStore } from '@/features/settings/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import {
  SUPPORTED_LOCALES,
  applyLocale,
  currentLocale,
  isSupportedLocale,
  t,
} from '@/shared/i18n/index.js'
import { errorMessage } from '@/shared/api/errors.js'

/**
 * The only way UI code changes the language. Optimistic: the UI switches at once, the choice is
 * saved to the server when signed in, and rolled back (with a toast) if that fails.
 */
export function useLocale() {
  const authStore = useAuthStore()
  const settingStore = useSettingStore()
  const toast = useNotification()

  const setLocale = async (code) => {
    if (!isSupportedLocale(code) || code === currentLocale()) return
    const previous = currentLocale()
    await applyLocale(code)
    if (!authStore.isAuthenticated) return
    try {
      await settingStore.updateSettings({ preferredLanguage: code })
      authStore.user = { ...authStore.user, preferredLanguage: code }
    } catch (error) {
      await applyLocale(previous)
      toast.error(errorMessage(error, t('settings.languageFailed')))
    }
  }

  return { locale: computed(() => currentLocale()), supported: SUPPORTED_LOCALES, setLocale }
}
