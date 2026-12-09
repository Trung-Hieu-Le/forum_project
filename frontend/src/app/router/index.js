import { createRouter, createWebHistory } from 'vue-router'
import { routes } from './routes.js'
import { authGuard } from './guards.js'

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach(authGuard)

export default router
