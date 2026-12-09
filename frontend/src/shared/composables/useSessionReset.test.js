import { describe, it, expect, beforeEach } from 'vitest'
import { createApp } from 'vue'
import { createPinia, defineStore, setActivePinia } from 'pinia'
import {
  clearRegisteredStores,
  resetAllStores,
  sessionResetPlugin,
} from '@/shared/composables/useSessionReset.js'

const useA = defineStore('a', {
  state: () => ({ items: [1, 2] }),
  actions: {
    onSessionReset() {
      this.hookCalls = (this.hookCalls || 0) + 1
    },
  },
})
const useB = defineStore('b', { state: () => ({ value: 'x' }) })

describe('session reset', () => {
  beforeEach(() => {
    clearRegisteredStores()
    const pinia = createPinia()
    pinia.use(sessionResetPlugin)
    createApp({}).use(pinia) // plugins only run once Pinia is installed in an app
    setActivePinia(pinia)
  })

  it('resets every registered store and calls the onSessionReset hook', () => {
    const a = useA()
    const b = useB()
    a.items = [9]
    b.value = 'changed'
    resetAllStores()
    expect(a.items).toEqual([1, 2])
    expect(b.value).toBe('x')
    expect(a.hookCalls).toBe(1)
  })

  it('leaves excluded stores untouched', () => {
    const a = useA()
    const b = useB()
    a.items = [9]
    b.value = 'changed'
    resetAllStores({ except: ['b'] })
    expect(a.items).toEqual([1, 2])
    expect(b.value).toBe('changed')
  })
})
