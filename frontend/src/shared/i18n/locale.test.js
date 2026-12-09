import { describe, it, expect, beforeEach, vi } from 'vitest'
import {
  applyLocale,
  currentLocale,
  resolveLocale,
  t,
  watchLocaleAcrossTabs,
} from '@/shared/i18n/index.js'

describe('locale selection', () => {
  beforeEach(async () => {
    localStorage.clear()
    vi.spyOn(navigator, 'language', 'get').mockReturnValue('fr-FR')
    await applyLocale('en', { persist: false })
  })

  it('prefers the user setting, then the saved choice, then the browser, then English', () => {
    localStorage.setItem('language', 'ja')
    expect(resolveLocale('vi')).toBe('vi')
    expect(resolveLocale(null)).toBe('ja')
    localStorage.clear()
    vi.spyOn(navigator, 'language', 'get').mockReturnValue('vi-VN')
    expect(resolveLocale(null)).toBe('vi')
    vi.spyOn(navigator, 'language', 'get').mockReturnValue('fr-FR')
    expect(resolveLocale(null)).toBe('en')
  })

  it('ignores unsupported values', () => {
    expect(resolveLocale('xx')).toBe('en')
  })

  it('loads messages lazily and updates <html lang> and storage', async () => {
    await applyLocale('vi')
    expect(currentLocale()).toBe('vi')
    expect(document.documentElement.lang).toBe('vi')
    expect(localStorage.getItem('language')).toBe('vi')
    expect(t('nav.login')).not.toBe('Login')
  })

  it('does not persist changes that came from another tab', async () => {
    watchLocaleAcrossTabs()
    window.dispatchEvent(new StorageEvent('storage', { key: 'language', newValue: 'ja' }))
    await vi.waitFor(() => expect(currentLocale()).toBe('ja'))
    expect(localStorage.getItem('language')).toBeNull()
  })
})
