import { createI18n } from 'vue-i18n'

const savedLanguage =
  typeof localStorage !== 'undefined' ? localStorage.getItem('language') || 'en' : 'en'

export default createI18n({
  legacy: false,
  locale: savedLanguage,
  fallbackLocale: 'en',
  messages: {
    en: {},
    vi: {},
    ja: {}
  }
})
