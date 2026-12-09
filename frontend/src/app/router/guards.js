import { useAuthStore } from '@/features/auth/store.js'

/**
 * Global navigation guard: hydrates the session once, then enforces the
 * guest / requiresAuth / requiresStaff / requiresAdmin route meta flags.
 */
export async function authGuard(to) {
  const authStore = useAuthStore()

  if (!authStore.hydrated) {
    await authStore.hydrate()
  }

  if (to.meta.guest && authStore.isAuthenticated) {
    return '/home'
  }
  if (to.meta.requiresAuth && !authStore.isAuthenticated) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAdmin && !authStore.isAdmin) {
    return '/error/403'
  }
  if (to.meta.requiresStaff && !authStore.isStaff) {
    return '/error/403'
  }
  return true
}
