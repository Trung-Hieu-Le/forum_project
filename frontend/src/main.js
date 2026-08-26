import { createApp } from 'vue'
import { createPinia } from 'pinia'
import router from './router'
import App from './App.vue'
import Notification from './components/Notification.vue'
import i18n from './i18n'
import './assets/main.css'

const app = createApp(App)
app.use(createPinia())
app.use(router)
app.use(i18n)
app.component('Notification', Notification)

router.isReady().then(() => {
  app.mount('#app')
})
