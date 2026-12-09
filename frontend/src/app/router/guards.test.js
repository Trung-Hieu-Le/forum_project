import { describe, it, expect, beforeEach, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { createRouter, createMemoryHistory } from 'vue-router'
import { routes } from './routes.js'
import { authGuard } from './guards.js'
import { useAuthStore } from '@/features/auth/store.js'
import { accessToken } from '@/shared/api/session.js'

vi.mock('@/shared/api/http.js', () => ({ default: {}, API_BASE_URL: '/api' }))

function makeRouter(auth) {
  setActivePinia(createPinia())
  const store = useAuthStore()
  store.hydrated = true
  store.user = auth.user
  accessToken.value = auth.token
  const router = createRouter({ history: createMemoryHistory(), routes })
  router.beforeEach(authGuard)
  return router
}

const user = (role) => ({ user: { id: 1, role }, token: 't' })

describe('route guards (layouts are parent routes)', () => {
  let router
  beforeEach(() => {
    router = makeRouter({ user: null, token: null })
  })

  it('sends anonymous users to /login with a redirect', async () => {
    await router.push('/threads')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.redirect).toBe('/threads')
  })

  it('keeps guests-only pages away from signed-in users', async () => {
    router = makeRouter(user('USER'))
    await router.push('/login')
    expect(router.currentRoute.value.path).toBe('/home')
  })

  it('inherits requiresAuth for nested routes (settings, admin)', async () => {
    await router.push('/settings/profile')
    expect(router.currentRoute.value.path).toBe('/login')
  })

  it('blocks non-staff from /admin and staff from /admin/users', async () => {
    router = makeRouter(user('USER'))
    await router.push('/admin')
    expect(router.currentRoute.value.path).toBe('/error/403')
    router = makeRouter(user('MODERATOR'))
    await router.push('/admin')
    expect(router.currentRoute.value.path).toBe('/admin')
    await router.push('/admin/users')
    expect(router.currentRoute.value.path).toBe('/error/403')
  })

  it('redirects / to /home and unknown paths to 404', async () => {
    router = makeRouter(user('USER'))
    await router.push('/')
    expect(router.currentRoute.value.path).toBe('/home')
    await router.push('/nope/nothing')
    expect(router.currentRoute.value.path).toBe('/error/404')
  })
})
