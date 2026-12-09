import { createApp } from 'vue'
import { createAppPinia } from '@/app/plugins/pinia.js'
import router from '@/app/router/index.js'
import App from '@/app/App.vue'
import i18n, { applyLocale, resolveLocale, watchLocaleAcrossTabs } from '@/shared/i18n/index.js'
import { bindSessionHooks, useAuthStore } from '@/features/auth/store.js'
import { loadLimits } from '@/shared/api/limits.js'
import '@/assets/styles/base.css'

const app = createApp(App)
app.use(createAppPinia())
app.use(router)
app.use(i18n)
bindSessionHooks(router)
watchLocaleAcrossTabs()

loadLimits() // value rules from the server; defaults apply until they arrive

// The first navigation hydrates the session, so the user's saved language is known by now.
router.isReady().then(async () => {
  const { user } = useAuthStore()
  await applyLocale(resolveLocale(user?.preferredLanguage), { persist: false })
  app.mount('#app')
})
