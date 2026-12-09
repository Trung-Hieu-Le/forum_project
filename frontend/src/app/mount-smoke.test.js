import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createRouter, createMemoryHistory } from 'vue-router'
import i18n from '@/shared/i18n/index.js'

// Every HTTP call resolves with an empty envelope: we only check that templates render.
vi.mock('@/shared/api/http.js', () => {
  const ok = () =>
    Promise.resolve({
      data: {
        data: { content: [], number: 0, totalPages: 0, totalElements: 0, hasNext: false },
        success: true,
      },
    })
  const http = { get: ok, post: ok, put: ok, patch: ok, delete: ok }
  return { default: http, API_BASE_URL: '/api' }
})
vi.mock('@/shared/api/wsClient.js', () => ({
  connectInboxSocket: vi.fn(),
  disconnectInboxSocket: vi.fn(),
}))

vi.stubGlobal(
  'IntersectionObserver',
  class {
    observe() {}
    disconnect() {}
    unobserve() {}
  }
)

const modules = import.meta.glob(['@/**/*.vue', '!@/app/App.vue'])

describe('every Vue SFC mounts without template warnings', () => {
  let warn
  beforeEach(() => {
    setActivePinia(createPinia())
    warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
  })
  afterEach(() => warn.mockRestore())

  for (const [path, load] of Object.entries(modules)) {
    it(path, async () => {
      const component = (await load()).default
      const router = createRouter({
        history: createMemoryHistory(),
        routes: [{ path: '/:p(.*)*', component: { template: '<div />' } }],
      })
      router.push('/')
      await router.isReady()
      mount(component, {
        props: {
          thread: { id: 1, title: 't', createdBy: {} },
          comment: { id: 1 },
          page: 0,
          totalPages: 1,
          modelValue: '',
        },
        global: {
          plugins: [createPinia(), router, i18n],
          stubs: { RichTextEditor: true, EditorContent: true },
        },
      })
      await flushPromises()
      const bad = warn.mock.calls
        .map((c) => String(c[0]))
        .filter((m) => /not defined|Failed to resolve|Unhandled/.test(m))
      expect(bad).toEqual([])
    })
  }
})
