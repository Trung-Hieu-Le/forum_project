import { createI18n } from 'vue-i18n'
import en from '@/shared/i18n/locales/en.json'

export const SUPPORTED_LOCALES = ['en', 'vi', 'ja']
export const DEFAULT_LOCALE = 'en'
export const LOCALE_STORAGE_KEY = 'language'

// English is bundled (it is the fallback); vi/ja are fetched on demand.
const loaders = {
  vi: () => import('@/shared/i18n/locales/vi.json'),
  ja: () => import('@/shared/i18n/locales/ja.json'),
}

const i18n = createI18n({
  legacy: false,
  locale: DEFAULT_LOCALE,
  fallbackLocale: DEFAULT_LOCALE,
  messages: { en },
})

export default i18n

/** Translate outside components (stores, composables). Inside components prefer `useI18n()`. */
export const t = (key, ...args) => i18n.global.t(key, ...args)

export const isSupportedLocale = (code) => SUPPORTED_LOCALES.includes(code)

/** The active locale code. Single source of truth for `Accept-Language` and `Intl` formatting. */
export const currentLocale = () => i18n.global.locale.value

/** `en-US` -> `en`; unsupported or missing -> null. */
function normalize(code) {
  const base = String(code || '')
    .toLowerCase()
    .split('-')[0]
  return isSupportedLocale(base) ? base : null
}

/**
 * Initial choice: signed-in user's preference -> saved choice -> browser language -> English.
 * Runs at app start and after login only; never from component lifecycle hooks.
 */
export function resolveLocale(userPreference) {
  const saved =
    typeof localStorage !== 'undefined' ? localStorage.getItem(LOCALE_STORAGE_KEY) : null
  const browser = typeof navigator !== 'undefined' ? navigator.language : null
  return normalize(userPreference) || normalize(saved) || normalize(browser) || DEFAULT_LOCALE
}

/**
 * Switch the UI language: load its messages, update i18n, `<html lang>`, and (unless the change came
 * from another tab) persist it for the next visit.
 */
export async function applyLocale(code, { persist = true } = {}) {
  const next = normalize(code) || DEFAULT_LOCALE
  if (loaders[next] && !i18n.global.availableLocales.includes(next)) {
    const messages = await loaders[next]()
    i18n.global.setLocaleMessage(next, messages.default)
  }
  i18n.global.locale.value = next
  document.documentElement.lang = next
  if (persist) localStorage.setItem(LOCALE_STORAGE_KEY, next)
  return next
}

/** Keep several tabs in step: another tab's choice arrives as a `storage` event. */
export function watchLocaleAcrossTabs() {
  window.addEventListener('storage', (event) => {
    if (event.key !== LOCALE_STORAGE_KEY) return
    const next = normalize(event.newValue)
    if (next && next !== currentLocale()) applyLocale(next, { persist: false })
  })
}
