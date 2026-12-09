import { describe, it, expect } from 'vitest'
import en from '@/shared/i18n/locales/en.json'
import vi from '@/shared/i18n/locales/vi.json'
import ja from '@/shared/i18n/locales/ja.json'

const flat = (obj, prefix = '') =>
  Object.entries(obj).flatMap(([key, value]) =>
    typeof value === 'object' ? flat(value, `${prefix}${key}.`) : [`${prefix}${key}`]
  )

describe('locale files', () => {
  const keys = flat(en).sort()
  it.each([
    ['vi', vi],
    ['ja', ja],
  ])('%s has exactly the same keys as en', (_, messages) => {
    expect(flat(messages).sort()).toEqual(keys)
  })
})
